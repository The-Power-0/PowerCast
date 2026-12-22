package org.fireplay

import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.jmdns.JmDNS

/** Optional DACP controls. Never send credentials to a host other than the connected sender. */
object RemotePlayback {
    private class Session(val id: String, val token: String, val peer: InetAddress)
    private val current = AtomicReference<Session?>(null)
    @Volatile var discovery: JmDNS? = null
    private val main = Handler(Looper.getMainLooper())
    private val commands = ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
        ArrayBlockingQueue<Runnable>(1))

    fun session(id: String, token: String, peer: ByteArray) {
        if (!ReceiverPolicy.validDacp(id, token) || peer.size != 4) return
        val address = InetAddress.getByAddress(peer)
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isMulticastAddress) return
        val old = current.get()
        if (old?.id == id && old.token == token && old.peer == address) return
        current.set(Session(id, token, address))
    }

    fun clear() { current.set(null); commands.queue.clear() }
    fun available() = current.get() != null && discovery != null

    fun send(command: String, result: (Boolean) -> Unit) {
        val session = current.get()
        val dns = discovery
        if (session == null || dns == null || !ReceiverPolicy.validCommand(command)) {
            main.post { result(false) }; return
        }
        try {
            commands.execute {
                var accepted = false
                var connection: HttpURLConnection? = null
                try {
                    if (current.get() === session && discovery === dns) {
                        val info = dns.getServiceInfo("_dacp._tcp.local.",
                            ReceiverPolicy.dacpService(session.id), 1500L)
                        // A matching service name is not sufficient. Check the
                        // source IP of the live RAOP session before sending its token.
                        if (info != null && ReceiverPolicy.matchesPeer(session.peer, info.inetAddresses, info.port) &&
                            current.get() === session && discovery === dns) {
                            val url = URL("http", session.peer.hostAddress, info.port, "/ctrl-int/1/" + command)
                            val conn = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
                            connection = conn
                            conn.instanceFollowRedirects = false
                            conn.connectTimeout = 1200
                            conn.readTimeout = 1200
                            conn.requestMethod = "GET"
                            conn.setRequestProperty("Active-Remote", session.token)
                            conn.setRequestProperty("Connection", "close")
                            if (current.get() === session && discovery === dns)
                                accepted = conn.responseCode in 200..299
                        }
                    }
                } catch (_: Exception) { /* Sender may not implement or advertise DACP. */ }
                finally { connection?.disconnect() }
                val success = accepted && current.get() === session
                main.post { result(success) }
            }
        } catch (_: RejectedExecutionException) { main.post { result(false) } }
    }
}
