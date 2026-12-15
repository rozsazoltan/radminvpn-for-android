package com.rozsazoltan.radminvpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rozsazoltan.radminvpn.MainActivity
import com.rozsazoltan.radminvpn.R
import com.rozsazoltan.radminvpn.data.PreferencesStore
import com.rozsazoltan.radminvpn.engine.EngineConfig
import com.rozsazoltan.radminvpn.engine.EngineState
import com.rozsazoltan.radminvpn.engine.Ip
import com.rozsazoltan.radminvpn.engine.SocketProtector
import com.rozsazoltan.radminvpn.engine.Tunnel
import com.rozsazoltan.radminvpn.model.AppSettings
import com.rozsazoltan.radminvpn.util.localizedContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Foreground VPN service: owns the engine lifecycle and the L3 TUN.
 *
 * Android has no TAP for regular apps, so the TUN carries IPv4 only
 * (26.0.0.0/8, MTU 1500) and [com.rozsazoltan.radminvpn.engine.L3Bridge] converts
 * packets to/from the Ethernet frames Radmin peers expect. Engine sockets are
 * excluded from the tunnel with [protect].
 */
class RadminVpnService : VpnService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var serviceGeneration = 0L

    override fun onCreate() {
        super.onCreate()
        serviceGeneration = EngineHost.registerService()
    }
    private var watcher: Job? = null
    private var bootWait: Job? = null
    private var tun: ParcelFileDescriptor? = null
    private var tunVip: Int? = null
    private var reader: Thread? = null
    // One flag per reader generation: re-establishing must never clear the
    // stop request of a reader that is still winding down.
    private var readerStop: AtomicBoolean? = null
    private val tunLock = Any()
    // Serializes Disconnect and the rename restart; while a restart is in
    // progress the watcher must not treat its intermediate STOPPED as the end.
    private val lifecycle = Mutex()
    @Volatile private var restarting = false
    private val reconnectInFlight = AtomicBoolean(false)
    private val protector = object : SocketProtector {
        override fun protect(socket: Socket): Boolean = this@RadminVpnService.protect(socket)
        override fun protect(socket: DatagramSocket): Boolean = this@RadminVpnService.protect(socket)
        override fun onProtectFailed(kind: String) {
            if (protectWarned.compareAndSet(false, true)) {
                Log.w(TAG, "VpnService.protect() refused a $kind socket; continuing unprotected (the tunnel only routes 26.0.0.0/8)")
            }
        }
    }
    private val protectWarned = AtomicBoolean(false)
    private val networkLock = Any()
    private val trackedNetworks = HashMap<Network, Int>()
    private val networkSelection = NetworkSelection<Network>()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkMonitorActive = false
    @Volatile private var networkReconnectJob: Job? = null
    private val networkChangeGeneration = AtomicLong()
    @Volatile private var disconnected = false

    private fun strings(): Context = localizedContext(this, PreferencesStore(this).settings().language)

    private fun text(@StringRes id: Int, vararg args: Any): String = strings().getString(id, *args)

    private fun quantity(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        strings().resources.getQuantityString(id, count, *args)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                disconnect()
                return START_NOT_STICKY
            }
            ACTION_RETRY_INTERFACE -> {
                synchronized(tunLock) { tunVip = null }
                EngineHost.state.value.takeIf { it.phase == EngineState.Phase.ONLINE }?.vip?.let { establish(it) }
                return START_STICKY
            }
            ACTION_RECONNECT -> {
                disconnected = false
                reconnect()
                return START_STICKY
            }
            ACTION_UPDATE_CONFIG -> {
                EngineHost.updateConfig { debugEndpoint(this, engineConfig(PreferencesStore(this).settings())) }
                return START_STICKY
            }
            else -> {
                disconnected = false
                connect(fromBoot = intent?.getBooleanExtra(EXTRA_FROM_BOOT, false) == true)
            }
        }
        return START_STICKY
    }

    private fun connect(fromBoot: Boolean = false) {
        startForegroundCompat(buildNotification(text(R.string.status_connecting)))
        if (prepare(this) != null) {
            bootWait?.cancel()
            bootWait = null
            EngineHost.setInterface(false, text(R.string.interface_permission_missing))
            notify(text(R.string.notification_permission_needed), reconnect = true)
            return
        }
        // A duplicate Connect while boot is waiting for a network must not bypass the wait.
        if (bootWait?.isActive == true) return
        if (fromBoot && !hasInternet()) {
            // After a reboot the broadcast can arrive before Wi-Fi or mobile data is usable.
            // Keep the foreground service and wait for a network instead of burning the
            // engine's connection retries while no network exists yet.
            bootWait = scope.launch {
                awaitNetworkReady(NETWORK_WAIT_MS)
                lifecycle.withLock {
                    if (isActive) {
                        bootWait = null
                        startEngineAndWatcher()
                    }
                }
            }
            return
        }
        startEngineAndWatcher()
    }

    private fun startEngineAndWatcher() {
        EngineHost.start(this, { debugEndpoint(this, engineConfig(PreferencesStore(this).settings())) }, protector)
        startNetworkMonitor()
        if (watcher?.isActive != true) {
            watcher = scope.launch {
                EngineHost.state
                    .map { Triple(it.phase, it.vip, it.peers.count { p -> p.link == com.rozsazoltan.radminvpn.engine.LinkState.CONNECTED }) }
                    .distinctUntilChanged()
                    .collect { (phase, vip, connected) ->
                        when (phase) {
                            EngineState.Phase.ONLINE -> {
                                if (vip != null && vip != synchronized(tunLock) { tunVip }) establish(vip)
                                if (prepare(this@RadminVpnService) != null) {
                                    notify(text(R.string.notification_permission_needed), reconnect = true)
                                } else {
                                    notify(quantity(R.plurals.notification_online, connected, Ip.format(vip ?: 0), connected))
                                }
                            }
                            EngineState.Phase.ERROR -> {
                                if (!restarting) {
                                    closeTun()
                                    notify(text(R.string.notification_connection_lost), reconnect = true)
                                } else {
                                    notify(text(R.string.status_connecting))
                                }
                            }
                            EngineState.Phase.STOPPED -> {
                                if (!restarting && EngineHost.engine?.isRunning != true) {
                                    closeTun()
                                    stopSelfCompat()
                                } else {
                                    notify(text(R.string.status_connecting))
                                }
                            }
                            else -> notify(text(R.string.status_connecting))
                        }
                    }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun hasInternet(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val networks = runCatching { cm.allNetworks }.getOrNull() ?: return false
        return networks.any { network ->
            val caps = cm.getNetworkCapabilities(network) ?: return@any false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
    }

    private fun networkScore(caps: NetworkCapabilities): Int? {
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        ) return null
        var score = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 2 else 0
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) score += 1
        return score
    }

    private fun startNetworkMonitor() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        synchronized(networkLock) {
            if (networkCallback != null) return
            val initial = HashMap<Network, Int>()
            @Suppress("DEPRECATION")
            for (network in cm.allNetworks) {
                val score = cm.getNetworkCapabilities(network)?.let(::networkScore) ?: continue
                initial[network] = score
            }
            trackedNetworks.clear()
            trackedNetworks.putAll(initial)
            networkSelection.replace(initial)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val caps = cm.getNetworkCapabilities(network) ?: return
                    updateTrackedNetwork(network, caps)
                }

                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    updateTrackedNetwork(network, capabilities)
                }

                override fun onLost(network: Network) {
                    val changed = synchronized(networkLock) {
                        if (!networkMonitorActive) return
                        if (trackedNetworks.remove(network) == null) return
                        networkSelection.replace(trackedNetworks)
                    }
                    if (changed) onUnderlyingNetworkChanged()
                }
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            networkMonitorActive = true
            if (runCatching { cm.registerNetworkCallback(request, callback) }.isSuccess) {
                networkCallback = callback
            } else {
                networkMonitorActive = false
            }
        }
    }

    private fun updateTrackedNetwork(network: Network, capabilities: NetworkCapabilities) {
        val changed = synchronized(networkLock) {
            if (!networkMonitorActive) return
            val score = networkScore(capabilities)
            val previous = trackedNetworks[network]
            if (score == null) {
                if (previous == null) return
                trackedNetworks.remove(network)
            } else {
                if (previous == score) return
                trackedNetworks[network] = score
            }
            networkSelection.replace(trackedNetworks)
        }
        if (changed) onUnderlyingNetworkChanged()
    }

    private fun stopNetworkMonitor() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val callback = synchronized(networkLock) {
            networkMonitorActive = false
            trackedNetworks.clear()
            networkSelection.replace(emptyMap())
            networkCallback.also { networkCallback = null }
        }
        if (callback != null) runCatching { cm?.unregisterNetworkCallback(callback) }
    }

    private fun onUnderlyingNetworkChanged() {
        if (disconnected || EngineHost.engine == null) return
        val generation = networkChangeGeneration.incrementAndGet()
        networkReconnectJob?.cancel()
        networkReconnectJob = scope.launch {
            // Give a Wi-Fi/mobile handover a moment to settle; rapid callback
            // bursts coalesce into one engine restart.
            delay(NETWORK_SWITCH_SETTLE_MS)
            if (!hasInternet()) awaitNetworkReady(NETWORK_WAIT_MS)
            while (reconnectInFlight.get() && isActive) delay(100)
            if (!isActive || networkChangeGeneration.get() != generation) return@launch
            if (disconnected || EngineHost.engine == null) return@launch
            reconnect(keepInterface = true, force = true, networkTriggered = true)
        }
    }

    /** Suspends until an internet-capable non-VPN network exists or the timeout elapses. */
    private suspend fun awaitNetworkReady(timeoutMs: Long) {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        if (hasInternet()) return
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { continuation ->
                val done = AtomicBoolean(false)
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (done.compareAndSet(false, true)) {
                            runCatching { cm.unregisterNetworkCallback(this) }
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    }
                }
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build()
                if (runCatching { cm.registerNetworkCallback(request, callback) }.isFailure) {
                    if (done.compareAndSet(false, true) && continuation.isActive) continuation.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                continuation.invokeOnCancellation {
                    if (done.compareAndSet(false, true)) runCatching { cm.unregisterNetworkCallback(callback) }
                }
            }
        }
    }

    private fun disconnect() {
        disconnected = true
        networkChangeGeneration.incrementAndGet()
        networkReconnectJob?.cancel()
        networkReconnectJob = null
        bootWait?.cancel()
        bootWait = null
        scope.launch {
            lifecycle.withLock {
                EngineHost.stop()
                closeTun()
                stopSelfCompat()
            }
        }
    }

    /**
     * Rename: same identity, new engine (like the daemon's Rename). Runs inside
     * the service so the watcher cannot stop it between the old engine's
     * STOPPED and the new engine's start.
     */
    private fun reconnect(keepInterface: Boolean = false, force: Boolean = false, networkTriggered: Boolean = false) {
        val state = EngineHost.state.value
        val running = EngineHost.engine?.isRunning == true && state.phase != EngineState.Phase.ERROR
        if (!force && running && state.phase in setOf(
                EngineState.Phase.PROVISIONING,
                EngineState.Phase.CONNECTING,
                EngineState.Phase.RECONNECTING,
            )
        ) return
        if (!reconnectInFlight.compareAndSet(false, true)) return
        restarting = true
        startForegroundCompat(buildNotification(text(R.string.status_connecting)))
        scope.launch {
            try {
                lifecycle.withLock {
                    if (networkTriggered && (disconnected || EngineHost.engine == null)) return@withLock
                    if (EngineHost.engine?.isRunning == true) EngineHost.stop()
                    // Rename clears the interface; a network switch keeps it attached
                    // so the VPN interface does not flap while only the engine restarts.
                    if (!keepInterface) closeTun()
                    connect()
                }
            } finally {
                restarting = false
                reconnectInFlight.set(false)
            }
        }
    }

    private fun establish(vip: Int) = synchronized(tunLock) {
        if (prepare(this) != null) {
            EngineHost.setInterface(false, text(R.string.interface_permission_missing))
            return@synchronized
        }
        closeTunLocked()
        val pfd = try {
            Builder()
                .setSession(text(R.string.app_name))
                .addAddress(Ip.format(vip), 8)
                .addRoute("26.0.0.0", 8)
                .setMtu(Tunnel.MTU)
                .setBlocking(false)
                .also { b -> PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE).let(b::setConfigureIntent) }
                .establish()
        } catch (e: Exception) {
            Log.w(TAG, "TUN setup failed: ${e.javaClass.simpleName}")
            null
        }
        if (pfd == null) {
            EngineHost.setInterface(false, text(R.string.interface_failed))
            return@synchronized
        }
        tun = pfd
        tunVip = vip
        val output = FileOutputStream(pfd.fileDescriptor)
        val writeLock = Any()
        EngineHost.packetSink = { packet ->
            try {
                synchronized(writeLock) { output.write(packet) }
            } catch (_: Exception) {
                // Interface closing or kernel queue full: drop like a full TAP queue.
            }
        }
        EngineHost.setInterface(true, null)
        val stop = AtomicBoolean(false)
        readerStop = stop
        reader = Thread({ readLoop(pfd, stop) }, "radminvpn-tun").apply {
            isDaemon = true
            start()
        }
    }

    /** Reads IPv4 packets with poll(2) so closing the interface stops the thread promptly. */
    private fun readLoop(pfd: ParcelFileDescriptor, stop: AtomicBoolean) {
        val fd = pfd.fileDescriptor
        val input = FileInputStream(fd)
        val buffer = ByteArray(Tunnel.MTU + 64)
        val poll = StructPollfd().apply {
            this.fd = fd
            events = OsConstants.POLLIN.toShort()
        }
        val pollfds = arrayOf(poll)
        while (!stop.get()) {
            try {
                poll.revents = 0
                if (Os.poll(pollfds, 500) <= 0) continue
                when (tunPollAction(
                    poll.revents.toInt(),
                    OsConstants.POLLIN,
                    OsConstants.POLLERR or OsConstants.POLLHUP or OsConstants.POLLNVAL,
                )) {
                    TunPollAction.STOP -> break
                    TunPollAction.WAIT -> continue
                    TunPollAction.READ -> Unit
                }
                val n = input.read(buffer)
                // The TUN is non-blocking: Android's FileInputStream returns 0
                // for EAGAIN after a spurious wakeup. Only -1 (EOF) is terminal.
                if (n < 0) break
                if (n == 0) continue
                EngineHost.engine?.sendIp(buffer, n)
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EAGAIN || e.errno == OsConstants.EINTR) continue
                break
            } catch (_: java.io.IOException) {
                // A persistently invalid/closed fd otherwise loops on POLLIN
                // and burns CPU. The interface can be retried from the UI.
                break
            } catch (_: Exception) {
                break
            }
        }
        // Release the input wrapper even when shutdown came from an older
        // reader generation. Its descriptor is owned by this TUN generation.
        runCatching { input.close() }
        // A previous generation must never clear a TUN established by a
        // reconnect, rename or manual retry after this reader started.
        synchronized(tunLock) {
            if (!stop.get() && readerStop === stop && tun === pfd) {
                Log.w(TAG, "TUN reader failed; interface can be retried")
                closeTunLocked()
                EngineHost.setInterface(false, text(R.string.interface_failed))
            }
        }
    }

    private fun closeTun() {
        // Never hold tunLock across the join: establish() needs the same lock,
        // and onDestroy() must not block the main thread.
        val stale: Thread? = synchronized(tunLock) { closeTunLocked() }
        stale?.join(1500)
    }

    private fun closeTunLocked(): Thread? {
        readerStop?.set(true)
        readerStop = null
        EngineHost.packetSink = null
        EngineHost.setInterface(false, null)
        runCatching { tun?.close() }
        val stale = reader
        reader = null
        tun = null
        tunVip = null
        return stale
    }

    override fun onRevoke() {
        // The user granted the VPN to another app or revoked it: stop like Disconnect.
        disconnect()
    }

    override fun onDestroy() {
        disconnected = true
        networkChangeGeneration.incrementAndGet()
        networkReconnectJob?.cancel()
        networkReconnectJob = null
        stopNetworkMonitor()
        val stale: Thread? = synchronized(tunLock) { closeTunLocked() }
        val expected = EngineHost.engine
        val generation = serviceGeneration
        scope.cancel()
        if (stale != null || expected != null) {
            Thread({
                expected?.let { EngineHost.stopAfterServiceDestroyed(generation, it) }
                stale?.join(1500)
            }, "radminvpn-service-close").apply {
                isDaemon = true
                start()
            }
        }
        super.onDestroy()
    }

    private fun stopSelfCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, notification, type)
    }

    private fun notify(text: String, reconnect: Boolean = false) {
        runCatching {
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text, reconnect))
        }
    }

    private fun reconnectPendingIntent(): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (prepare(this) != null) {
            val intent = Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_CONNECT, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            PendingIntent.getActivity(this, 2, intent, flags)
        } else {
            val intent = Intent(this, RadminVpnService::class.java).setAction(ACTION_RECONNECT)
            PendingIntent.getService(this, 2, intent, flags)
        }
    }

    private fun buildNotification(content: String, showReconnect: Boolean = false): Notification {
        ensureChannel(this)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RadminVpnService::class.java).setAction(ACTION_DISCONNECT), PendingIntent.FLAG_IMMUTABLE,
        )
        val context = strings()
        val builder = NotificationCompat.Builder(this, context.getString(R.string.vpn_channel_id))
            .setContentTitle(context.getString(R.string.vpn_active))
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(open)
        if (showReconnect) builder.addAction(0, context.getString(R.string.reconnect), reconnectPendingIntent())
        return builder
            .addAction(0, context.getString(R.string.disconnect), stop)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "RadminVPN"
        private const val NOTIF_ID = 41
        const val ACTION_CONNECT = "com.rozsazoltan.radminvpn.CONNECT"
        const val ACTION_DISCONNECT = "com.rozsazoltan.radminvpn.DISCONNECT"
        const val ACTION_RETRY_INTERFACE = "com.rozsazoltan.radminvpn.RETRY_INTERFACE"
        const val ACTION_UPDATE_CONFIG = "com.rozsazoltan.radminvpn.UPDATE_CONFIG"
        const val ACTION_RECONNECT = "com.rozsazoltan.radminvpn.RECONNECT"
        const val EXTRA_FROM_BOOT = "com.rozsazoltan.radminvpn.EXTRA_FROM_BOOT"
        private const val NETWORK_WAIT_MS = 60_000L
        private const val NETWORK_SWITCH_SETTLE_MS = 500L

        fun ensureChannel(context: Context) {
            val localized = localizedContext(context, PreferencesStore(context).settings().language)
            val channel = NotificationChannel(
                localized.getString(R.string.vpn_channel_id),
                localized.getString(R.string.vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        fun engineConfig(s: AppSettings) = EngineConfig(
            nodeName = s.nodeName,
            forceRelay = s.forceRelay,
            autoReconnect = s.autoReconnect,
            reconnectAttempts = s.reconnectAttempts,
            reconnectBaseDelaySeconds = s.reconnectBaseDelaySeconds,
            // This app connects the phone to a Radmin VPN network; LAN broadcast fan-out is not used.
            outgoingBroadcasts = false,
        )

        /**
         * Debuggable builds only: `files/debug-endpoint.json` ({"host","port","modulus"}) points the
         * engine at a local synthetic coordinator (like the Rust CLI `--host`). Release builds ignore it.
         */
        fun debugEndpoint(context: Context, config: EngineConfig): EngineConfig {
            if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return config
            val file = java.io.File(context.filesDir, "debug-endpoint.json")
            if (!file.isFile || file.length() > 4096) return config
            return runCatching {
                val o = org.json.JSONObject(file.readText())
                config.copy(
                    host = o.getString("host").also { Ip.parse(it) },
                    port = o.getInt("port"),
                    modulus = com.rozsazoltan.radminvpn.engine.hexToBytes(o.getString("modulus")),
                )
            }.getOrElse { config }
        }

        fun send(context: Context, action: String, fromBoot: Boolean = false) {
            val intent = Intent(context, RadminVpnService::class.java).setAction(action)
            if (action == ACTION_CONNECT) {
                if (fromBoot) intent.putExtra(EXTRA_FROM_BOOT, true)
                runCatching { ContextCompat.startForegroundService(context, intent) }
                    .onFailure { Log.w(TAG, "Could not start service for $action: ${it.javaClass.simpleName}") }
            } else {
                runCatching { context.startService(intent) }
            }
        }
    }
}
