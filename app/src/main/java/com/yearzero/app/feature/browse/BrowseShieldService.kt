package com.yearzero.app.feature.browse

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import com.yearzero.app.appContainer
import java.io.DataInputStream
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The adult-site trigger. A VPN that never leaves the phone: it takes only the site-name lookups (DNS) of
 * the browsing apps in [BrowseApps], refuses adult ones and tells Nila. Page traffic does not pass through it.
 *
 * It is an allow-list on purpose. Payment apps are not on it, so for them this VPN does not exist
 * (enforced by GooglePaySafetyTest). It replaces the accessibility service, which made Google Pay refuse.
 */
class BrowseShieldService : VpnService() {
    @Volatile private var session: Session? = null
    @Volatile private var destroyed = false

    /**
     * A fixed Private DNS, or null. Android then insists on that provider inside the tunnel too, where it cannot
     * be reached, and every browser loses the internet. So the shield stands down until it is set to Automatic.
     */
    @Volatile private var fixedDns: String? = null

    /** YearZero is outside its own tunnel, so its default network is the real one. */
    private val networkWatch = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            val host = if (Build.VERSION.SDK_INT >= 28) properties.privateDnsServerName else null
            if (host == fixedDns) return
            fixedDns = host
            appContainer.appScope.launch {
                if (host != null) appContainer.browseSettings.setUpstream(host)
                apply()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fixedDns = BrowseApps.fixedPrivateDns(this)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkWatch)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            close()
            stopSelf()
            return START_NOT_STICKY
        }
        appContainer.appScope.launch { apply() }
        return START_STICKY
    }

    private suspend fun apply() {
        val config = appContainer.browseSettings.current()
        if (!config.shieldOn || prepare(this) != null) {
            close()
            stopSelf()
        } else open(config)
    }

    /** Another VPN took over, or it was switched off in Android's settings. */
    override fun onRevoke() {
        close()
        stopSelf()
    }

    override fun onDestroy() {
        destroyed = true
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkWatch)
        close()
        super.onDestroy()
    }

    @Synchronized
    private fun open(config: BrowseConfig) {
        close()
        // The service stays, so it can open the tunnel once the Private DNS is Automatic.
        if (destroyed || fixedDns != null) return
        val apps = BrowseApps.watched(this, appContainer.paymentGuard)
        // An empty allow-list would mean "every app", payment apps included.
        if (apps.isEmpty()) return stopSelf()
        val builder = Builder().setSession("YearZero browsing shield").setMtu(MTU).setBlocking(false)
            .addAddress(OWN_ADDRESS, 32).addDnsServer(DNS_ADDRESS).addRoute(DNS_ADDRESS, 32)
            // Lets IPv6 pages keep loading outside the tunnel.
            .allowFamily(OsConstants.AF_INET6)
        if (Build.VERSION.SDK_INT >= 29) builder.setMetered(false)
        var added = 0
        for (app in apps) {
            try {
                builder.addAllowedApplication(app)
                added++
            } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                // Uninstalled a moment ago.
            }
        }
        if (added == 0) return stopSelf()
        val tunnel = try {
            builder.establish()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Shield could not start: ${e.javaClass.simpleName}")
            null
        } ?: return stopSelf()
        session = Session(tunnel, config).also { it.start() }
        _running.value = true
    }

    @Synchronized
    private fun close() {
        session?.stop()
        session = null
        _running.value = false
    }

    private inner class Session(private val tunnel: ParcelFileDescriptor, private val config: BrowseConfig) {
        private val wake: Array<FileDescriptor> = Os.pipe()
        private val output = FileOutputStream(tunnel.fileDescriptor)
        private val upstream = Upstream(this@BrowseShieldService, config.upstreamHost)
        private val workers = ThreadPoolExecutor(0, 24, 20, TimeUnit.SECONDS, SynchronousQueue())
        @Volatile private var open = true

        fun start() = Thread(::readLoop, "browse-shield").start()

        fun stop() {
            open = false
            // Closing the tunnel would not wake a waiting read, so the pipe does.
            try {
                Os.write(wake[1], byteArrayOf(1), 0, 1)
            } catch (_: Exception) {
            }
        }

        private fun readLoop() {
            val packet = ByteArray(MTU)
            val tun = StructPollfd().apply { fd = tunnel.fileDescriptor; events = OsConstants.POLLIN.toShort() }
            val stop = StructPollfd().apply { fd = wake[0]; events = OsConstants.POLLIN.toShort() }
            try {
                while (open) {
                    try {
                        Os.poll(arrayOf(tun, stop), -1)
                        if (!open || stop.revents.toInt() != 0) break
                        if (tun.revents.toInt() and OsConstants.POLLIN == 0) break
                        val size = Os.read(tunnel.fileDescriptor, packet, 0, packet.size)
                        if (size > 0) DnsPackets.parse(packet, size)?.let(::handle)
                    } catch (e: ErrnoException) {
                        if (e.errno != OsConstants.EAGAIN && e.errno != OsConstants.EINTR) break
                    }
                }
            } finally {
                open = false
                synchronized(this@BrowseShieldService) {
                    if (session === this) {
                        session = null
                        _running.value = false
                    }
                }
                workers.shutdownNow()
                upstream.close()
                synchronized(output) { runCatching { tunnel.close() } }
                wake.forEach { runCatching { Os.close(it) } }
            }
        }

        private fun handle(query: DnsQuery) {
            if (AdultSites.matches(query.host, config.extraSites)) {
                write(query, query.refused())
                appContainer.browseTriggers.onAdultSite()
                return
            }
            // Firefox's own signal to keep using the phone's DNS rather than a private one.
            if (query.host == "use-application-dns.net") return write(query, query.refused())
            try {
                workers.execute { write(query, upstream.ask(query.payload) ?: query.failed()) }
            } catch (_: RejectedExecutionException) {
                write(query, query.failed())
            }
        }

        private fun write(query: DnsQuery, dns: ByteArray) {
            if (dns.size + 28 > MTU) return
            val packet = DnsPackets.reply(query, dns)
            synchronized(output) {
                if (!open) return
                try {
                    output.write(packet)
                } catch (_: IOException) {
                    // The tunnel just closed.
                }
            }
        }
    }

    companion object {
        private const val TAG = "YearZero"
        private const val ACTION_STOP = "com.yearzero.app.SHIELD_STOP"
        private const val MTU = 8_192
        private const val OWN_ADDRESS = "10.77.27.1"
        private const val DNS_ADDRESS = "10.77.27.2"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        /** Starts it, or restarts it with new settings. Does nothing visible when switched off or not yet allowed. */
        fun refresh(context: Context) = send(context, Intent(context, BrowseShieldService::class.java))

        fun stop(context: Context) = send(context, Intent(context, BrowseShieldService::class.java).setAction(ACTION_STOP))

        private fun send(context: Context, intent: Intent) {
            try {
                context.startService(intent)
            } catch (_: IllegalStateException) {
                // Not allowed from the background just now; the guardian service tries again.
            }
        }
    }
}

/** Where lookups that are fine go: the user's own private DNS (over TLS) if they had one, else the network's DNS. */
private class Upstream(private val service: VpnService, private val privateHost: String?) {
    private val connectivity = service.getSystemService(ConnectivityManager::class.java)
    private val idle = ConcurrentLinkedDeque<Pair<Network, SSLSocket>>()
    @Volatile private var closed = false

    fun ask(query: ByteArray): ByteArray? {
        val network = network() ?: return null
        if (privateHost != null) askPrivate(network, privateHost, query)?.let { return it }
        val servers = connectivity.getLinkProperties(network)?.dnsServers.orEmpty()
        return servers.take(3).firstNotNullOfOrNull { askPlain(network, it, query) }
    }

    /** YearZero is not in the tunnel itself, but check anyway: asking the tunnel would loop. */
    private fun network(): Network? = connectivity.activeNetwork?.takeIf { n ->
        connectivity.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == false
    }

    private fun askPlain(network: Network, server: InetAddress, query: ByteArray): ByteArray? = try {
        DatagramSocket().use { socket ->
            service.protect(socket)
            network.bindSocket(socket)
            socket.soTimeout = 3_000
            socket.connect(InetSocketAddress(server, 53))
            socket.send(DatagramPacket(query, query.size))
            val answer = DatagramPacket(ByteArray(4_096), 4_096)
            socket.receive(answer)
            answer.data.copyOf(answer.length).takeIf { sameId(it, query) }
        }
    } catch (_: IOException) {
        null
    }

    /** DNS over TLS, reusing connections because each new one costs several round trips. */
    private fun askPrivate(network: Network, host: String, query: ByteArray): ByteArray? {
        while (true) {
            val (home, socket) = idle.pollFirst() ?: break
            if (home == network) exchange(network, socket, query)?.let { return it } else runCatching { socket.close() }
        }
        val fresh = try {
            connect(network, host)
        } catch (_: IOException) {
            return null
        }
        return exchange(network, fresh, query)
    }

    private fun connect(network: Network, host: String): SSLSocket {
        val plain = network.socketFactory.createSocket()
        try {
            service.protect(plain)
            plain.connect(InetSocketAddress(network.getByName(host), 853), 3_000)
            plain.soTimeout = 4_000
            val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, host, 853, true) as SSLSocket
            tls.sslParameters = tls.sslParameters.also { p: SSLParameters -> p.endpointIdentificationAlgorithm = "HTTPS" }
            tls.startHandshake()
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, tls.session)) throw IOException("wrong certificate")
            return tls
        } catch (e: IOException) {
            runCatching { plain.close() }
            throw e
        }
    }

    private fun exchange(network: Network, socket: SSLSocket, query: ByteArray): ByteArray? = try {
        socket.outputStream.write(byteArrayOf((query.size shr 8).toByte(), query.size.toByte()) + query)
        socket.outputStream.flush()
        val input = DataInputStream(socket.inputStream)
        val answer = ByteArray(input.readUnsignedShort()).also(input::readFully)
        if (sameId(answer, query)) {
            if (closed) socket.close() else idle.addFirst(network to socket)
            answer
        } else {
            socket.close()
            null
        }
    } catch (_: IOException) {
        runCatching { socket.close() }
        null
    }

    private fun sameId(answer: ByteArray, query: ByteArray) = answer.size >= 12 && answer[0] == query[0] && answer[1] == query[1]

    fun close() {
        closed = true
        while (true) runCatching { (idle.pollFirst() ?: return).second.close() }
    }
}
