package org.fireplay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import java.net.Inet4Address
import java.util.Locale
import java.util.concurrent.Executors
import javax.jmdns.JmDNS
import javax.jmdns.ServiceInfo as JmdnsServiceInfo

/** Foreground receiver. All native start/stop and mDNS operations are serialized off main. */
class FirePlayService : Service() {
    companion object {
        private const val TAG = "PowerCast"
        private const val CHANNEL_ID = "powercast-svc"
        private const val NOTIF_ID = 1
        const val AIRPLAY_PORT = 7000
        const val RAOP_PORT = 7000
        // Shared across service instances so an asynchronous teardown cannot
        // race the next instance's nativeStart.
        private val worker = Executors.newSingleThreadExecutor()
    }
    private data class Lan(val network: Network, val address: Inet4Address)
    private val main = Handler(Looper.getMainLooper())
    private lateinit var connectivity: ConnectivityManager
    private lateinit var prefs: SharedPreferences
    private var callbackRegistered = false
    @Volatile private var alive = false
    private var queued = false // main-thread only
    private var dirty = false
    private var failures = 0
    private var multicastLock: WifiManager.MulticastLock? = null
    // Worker-thread only
    private var jmdns: JmDNS? = null
    private var nativeRunning = false
    private var boundLan: Lan? = null
    private var boundName: String? = null
    private lateinit var pi: String
    private lateinit var mac: String

    private val reconcile = Runnable {
        if (alive) {
            if (queued) dirty = true
            else {
                queued = true
                dirty = false
                val lan = pickLan()
                val name = ReceiverPreferences.name(this)
                worker.execute {
                    val ready = if (alive) reconcileReceiver(lan, name) else false
                    main.post {
                        queued = false
                        if (alive) {
                            if (dirty) schedule(0)
                            else if (!ready && lan != null) {
                                failures++
                                schedule(ReceiverPolicy.retryMillis(failures))
                            } else {
                                failures = 0
                                // Fallback only when callback registration is unavailable.
                                if (!callbackRegistered) schedule(60000)
                            }
                        }
                    }
                }
            }
        }
    }
    private fun schedule(delay: Long = 750) {
        if (!alive) return
        main.removeCallbacks(reconcile)
        if (queued) dirty = true
        else main.postDelayed(reconcile, delay)
    }
    private fun networkChanged() { main.post { failures = 0; schedule() } }
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = networkChanged()
        override fun onLost(network: Network) = networkChanged()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = networkChanged()
    }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == ReceiverPreferences.NAME) {
            failures = 0
            schedule(0)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        alive = true
        prefs = ReceiverPreferences.prefs(this)
        pi = ReceiverPreferences.identity(this)
        val raw = pi.replace("-", "")
        mac = "02:" + raw.take(10).chunked(2).joinToString(":")
        MainActivity.appContext = applicationContext
        connectivity = getSystemService(ConnectivityManager::class.java)
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "PowerCast",
            NotificationManager.IMPORTANCE_LOW))
        val notification = notification("Starting receiver")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(NOTIF_ID, notification)
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
        try {
            // Wi-Fi or Ethernet, including a LAN without internet access.
            connectivity.registerNetworkCallback(NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).build(), networkCallback)
            callbackRegistered = true
        } catch (e: RuntimeException) { Log.w(TAG, "LAN monitoring unavailable", e) }
        schedule(0)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        schedule(0)
        return START_STICKY
    }

    private fun pickLan(): Lan? {
        return try {
            val networks = (listOfNotNull(connectivity.activeNetwork) + connectivity.allNetworks.toList()).distinct()
            for (network in networks) {
                val caps = connectivity.getNetworkCapabilities(network) ?: continue
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                val address = connectivity.getLinkProperties(network)?.linkAddresses
                    ?.map { it.address }?.filterIsInstance<Inet4Address>()
                    ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress && !it.isAnyLocalAddress }
                if (address != null) return Lan(network, address)
            }
            null
        } catch (e: RuntimeException) { Log.w(TAG, "LAN address unavailable", e); null }
    }

    private fun reconcileReceiver(lan: Lan?, name: String): Boolean {
        if (nativeRunning && boundLan == lan && boundName == name && jmdns != null) return true
        // Only a real LAN/receiver name change restarts the native receiver.
        if (boundLan != lan || boundName != name || lan == null) stopReceiver()
        boundLan = lan
        boundName = name
        NowPlaying.receiverName(name)
        if (!alive || lan == null) {
            status("Waiting for Wi-Fi or Ethernet")
            return false
        }
        return try {
            if (!nativeRunning) {
                status("Starting AirPlay receiver")
                MainActivity.nativeSetAudioProfile(AudioPreferences.profile(this))
                AudioPreferences.applySpatial(this)
                val rc = MainActivity.nativeStart(name, AIRPLAY_PORT, RAOP_PORT, mac, pi,
                    filesDir.resolve("airplay.key").absolutePath)
                if (rc < 0) {
                    MainActivity.nativeStop()
                    status("Receiver unavailable · retrying")
                    return false
                }
                nativeRunning = true
            }
            if (!alive) return false
            if (jmdns == null) {
                acquireMulticastLock()
                val j = JmDNS.create(lan.address, name)
                jmdns = j
                j.registerService(JmdnsServiceInfo.create("_airplay._tcp.local.", name,
                    AIRPLAY_PORT, 0, 0, MainActivity.nativeGetTxtRecordsAirplay()))
                j.registerService(JmdnsServiceInfo.create("_raop._tcp.local.",
                    mac.replace(":", "").uppercase(Locale.ROOT) + "@" + name,
                    RAOP_PORT, 0, 0, MainActivity.nativeGetTxtRecordsRaop()))
                RemotePlayback.discovery = j
            }
            status("Ready for AirPlay")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Receiver advertisement failed; retrying", e)
            stopDiscovery()
            status("Discovery unavailable · retrying")
            false
        }
    }

    private fun acquireMulticastLock() {
        if (multicastLock?.isHeld == true) return
        try {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicastLock = wifi.createMulticastLock("powercast-mdns").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: RuntimeException) { Log.w(TAG, "Multicast lock unavailable", e) }
    }

    private fun stopDiscovery() {
        RemotePlayback.discovery = null
        val old = jmdns
        jmdns = null
        try { old?.close() } catch (_: Exception) {}
        try { multicastLock?.takeIf { it.isHeld }?.release() } catch (_: RuntimeException) {}
        multicastLock = null
    }

    private fun stopReceiver() {
        stopDiscovery()
        RemotePlayback.clear()
        if (nativeRunning) {
            MainActivity.nativeStop()
            nativeRunning = false
            NowPlaying.disconnected()
        }
        boundLan = null
        boundName = null
    }

    override fun onDestroy() {
        alive = false
        main.removeCallbacks(reconcile)
        prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        if (callbackRegistered) {
            try { connectivity.unregisterNetworkCallback(networkCallback) } catch (_: RuntimeException) {}
        }
        worker.execute { stopReceiver() }
        super.onDestroy()
    }

    private fun status(value: String) {
        main.post {
            if (alive) {
                NowPlaying.receiverStatus(value)
                getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(value))
            }
        }
    }

    private fun notification(value: String): Notification {
        val pending = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL_ID).setContentTitle("PowerCast")
            .setContentText(value).setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(pending).setOngoing(true).build()
    }
}
