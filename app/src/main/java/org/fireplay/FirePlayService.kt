package org.fireplay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import java.net.InetAddress
import javax.jmdns.JmDNS
import javax.jmdns.ServiceInfo as JmdnsServiceInfo

class FirePlayService : Service() {

    private var multicastLock: WifiManager.MulticastLock? = null
    private var jmdns: JmDNS? = null
    @Volatile private var started = false
    private val discovery = java.util.concurrent.Executors.newSingleThreadExecutor()

    companion object {
        private const val TAG = "PowerCast"
        private const val CHANNEL_ID = "powercast-svc"
        private const val NOTIF_ID = 1
        const val AIRPLAY_PORT = 7000
        const val RAOP_PORT = 7000
        var deviceMac = "00:15:5d:62:9a:dd"
        var receiverName = "PowerCast"
        var devicePi = "00000000-0000-0000-0000-000000000000"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForegroundWithNotif()
        acquireMulticastLock()
        MainActivity.appContext = applicationContext
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!started) {
            started = true
            generateDeviceId()
            val keyFile = filesDir.resolve("airplay.key").absolutePath
            val rc = MainActivity.nativeStart(receiverName, AIRPLAY_PORT, RAOP_PORT, deviceMac, devicePi, keyFile)
            if (rc < 0) {
                Log.e(TAG, "Receiver failed to bind port $AIRPLAY_PORT: $rc")
                started = false
                MainActivity.nativeStop()
                stopSelf()
                return START_NOT_STICKY
            }
            val airplayTxt = MainActivity.nativeGetTxtRecordsAirplay()
            val raopTxt = MainActivity.nativeGetTxtRecordsRaop()
            discovery.execute { if (started) startJmdns(airplayTxt, raopTxt) }
        }
        return START_STICKY
    }

    private fun generateDeviceId() {
        val prefs = getSharedPreferences("powercast", MODE_PRIVATE)
        if (!prefs.contains("pi")) {
            prefs.edit()
                .putString("pi", java.util.UUID.randomUUID().toString())
                .apply()
        }
        devicePi = prefs.getString("pi", "")!!
        // UUID-derived locally administered MAC is stable and unique even on
        // Fire OS devices which hide their Wi-Fi hardware address.
        val raw = java.util.UUID.fromString(devicePi).toString().replace("-", "")
        deviceMac = "02:" + raw.take(10).chunked(2).joinToString(":")
        receiverName = prefs.getString("receiver_name", null)
            ?.takeIf { it.isNotBlank() } ?: "PowerCast-" + raw.take(4).uppercase(java.util.Locale.ROOT)
        NowPlaying.receiverName(receiverName)
        Log.i(TAG, "service: deviceMac=$deviceMac pi=$devicePi")
    }

    override fun onDestroy() {
        started = false
        discovery.execute { stopJmdns() }
        discovery.shutdown()
        MainActivity.nativeStop()
        NowPlaying.disconnected()
        multicastLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(CHANNEL_ID, "PowerCast",
                NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }
    }

    private fun startForegroundWithNotif() {
        val notif: Notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("PowerCast")
                .setContentText("Ready to receive AirPlay")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .build()
        else
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("PowerCast")
                .setContentText("Ready to receive AirPlay")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun acquireMulticastLock() {
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifi.createMulticastLock("powercast-mdns").apply {
            setReferenceCounted(false)
            acquire()
        }
        Log.i(TAG, "service: MulticastLock acquired")
    }

    private fun startJmdns(airplayTxt: Map<String, String>, raopTxt: Map<String, String>) {
        try {
            val addr = pickLanAddress()
            Log.i(TAG, "service: jmDNS binding to $addr")
            val j = JmDNS.create(addr, receiverName)
            jmdns = j

            j.registerService(JmdnsServiceInfo.create(
                "_airplay._tcp.local.", receiverName, AIRPLAY_PORT, 0, 0, airplayTxt))
            j.registerService(JmdnsServiceInfo.create(
                "_raop._tcp.local.", deviceMac.replace(":", "").uppercase(java.util.Locale.ROOT) + "@" + receiverName, RAOP_PORT, 0, 0, raopTxt))

            Log.i(TAG, "service: jmDNS registered both services")
        } catch (t: Throwable) {
            Log.e(TAG, "service: jmDNS start failed", t)
        }
    }

    private fun stopJmdns() {
        try {
            jmdns?.unregisterAllServices()
            jmdns?.close()
        } catch (_: Throwable) {}
        jmdns = null
    }

    private fun pickLanAddress(): InetAddress {
        val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
        while (interfaces.hasMoreElements()) {
            val nic = interfaces.nextElement()
            if (nic.isLoopback || !nic.isUp) continue
            val addrs = nic.inetAddresses
            while (addrs.hasMoreElements()) {
                val a = addrs.nextElement()
                if (!a.isLoopbackAddress && a is java.net.Inet4Address
                    && !a.isLinkLocalAddress) {
                    return a
                }
            }
        }
        return InetAddress.getLocalHost()
    }
}
