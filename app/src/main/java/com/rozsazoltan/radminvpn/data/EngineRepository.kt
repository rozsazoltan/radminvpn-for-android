package com.rozsazoltan.radminvpn.data

import android.content.Context
import androidx.annotation.StringRes
import com.rozsazoltan.radminvpn.R
import com.rozsazoltan.radminvpn.engine.CommandResult
import com.rozsazoltan.radminvpn.engine.Engine
import com.rozsazoltan.radminvpn.engine.EngineEvent
import com.rozsazoltan.radminvpn.engine.EngineState
import com.rozsazoltan.radminvpn.engine.Ip
import com.rozsazoltan.radminvpn.engine.LinkState
import com.rozsazoltan.radminvpn.engine.NetworkOperation
import com.rozsazoltan.radminvpn.model.ActivityEvent
import com.rozsazoltan.radminvpn.model.AppSettings
import com.rozsazoltan.radminvpn.model.ConnectionStatus
import com.rozsazoltan.radminvpn.model.MemberRole
import com.rozsazoltan.radminvpn.model.NetworkInfo
import com.rozsazoltan.radminvpn.model.NetworkMember
import com.rozsazoltan.radminvpn.model.Snapshot
import com.rozsazoltan.radminvpn.util.localizedContext
import com.rozsazoltan.radminvpn.vpn.EngineHost
import com.rozsazoltan.radminvpn.vpn.RadminVpnService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * Real repository: talks to the Kotlin engine owned by [EngineHost] and the
 * foreground [RadminVpnService]. Settings persist separately from the
 * encrypted identity; private passwords are zeroed and never stored.
 */
class EngineRepository(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : VpnRepository {
    private val app = context.applicationContext
    private val prefs = PreferencesStore(app)
    private val preferenceWrites = PreferenceTransactions()
    private val ids = AtomicLong(1)

    private val _settings = MutableStateFlow(prefs.settings())
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _pinnedNetworks = MutableStateFlow(prefs.pinnedNetworks())
    override val pinnedNetworks: StateFlow<Set<String>> = _pinnedNetworks.asStateFlow()

    private val _activity = MutableStateFlow<List<ActivityEvent>>(emptyList())
    override val activity: StateFlow<List<ActivityEvent>> = _activity.asStateFlow()

    override val snapshot: StateFlow<Snapshot> = combine(
        EngineHost.state, EngineHost.interfaceStatus,
    ) { state, iface ->
        SnapshotMapper.map(state, iface.ready, iface.error)
    }.stateIn(scope, SharingStarted.Eagerly, Snapshot())

    override val status: StateFlow<ConnectionStatus> = EngineHost.state
        .map { SnapshotMapper.status(it, EngineHost.engine?.isRunning == true) }
        .stateIn(scope, SharingStarted.Eagerly, ConnectionStatus())

    init {
        scope.launch {
            EngineHost.events.collect { push(localize(it.event), it.event.error, eventNetworks(it.event)) }
        }
        if (prefs.hasCorruptValues()) push(text(R.string.preferences_repaired), true)
    }

    private fun text(@StringRes id: Int, vararg args: Any): String =
        localizedContext(app, _settings.value.language).getString(id, *args)

    private fun localize(event: EngineEvent): String = when (event) {
        EngineEvent.WifiDirect -> text(R.string.event_wifi_direct)
        EngineEvent.WifiRelayOnly -> text(R.string.event_wifi_relay_only)
        EngineEvent.Registering -> text(R.string.event_registering)
        EngineEvent.Registered -> text(R.string.event_registered)
        is EngineEvent.Online -> text(R.string.event_online, event.vip)
        is EngineEvent.Redirected -> text(R.string.event_redirected, event.host)
        is EngineEvent.RegistrationFailed -> text(R.string.event_registration_failed, event.detail)
        is EngineEvent.ConnectionFailed -> text(R.string.event_connection_failed, event.detail)
        is EngineEvent.ConnectionLost -> text(R.string.event_connection_lost, event.detail)
        EngineEvent.RelayDisabled -> text(R.string.event_relay_disabled)
        is EngineEvent.PeerConnected -> text(
            if (event.incoming) R.string.event_peer_connected_incoming else R.string.event_peer_connected,
            event.name,
            event.transport,
        )
        is EngineEvent.PeerIssue -> text(R.string.event_peer_error, event.name, event.detail)
    }

    private fun eventNetworks(event: EngineEvent): Set<String> = when (event) {
        is EngineEvent.PeerConnected -> peerNetworks(event.name)
        is EngineEvent.PeerIssue -> peerNetworks(event.name)
        else -> emptySet()
    }

    private fun peerNetworks(name: String): Set<String> = EngineHost.state.value.peers
        .filter { it.name == name }
        .flatMapTo(HashSet()) { it.networkIds }

    private fun push(text: String, isError: Boolean = false, networkIds: Set<String> = emptySet()) {
        _activity.update {
            (listOf(ActivityEvent(ids.getAndIncrement(), text, isError, networkIds)) + it).take(40)
        }
    }

    private fun engine(): Engine? = EngineHost.engine?.takeIf { it.isRunning }

    private suspend fun await(block: (Engine, (CommandResult) -> Unit) -> Unit): CommandResult {
        val e = engine() ?: return CommandResult.Failed(text(R.string.error_not_connected))
        val deferred = CompletableDeferred<CommandResult>()
        block(e) { deferred.complete(it) }
        return deferred.await()
    }

    override suspend fun connect() {
        RadminVpnService.send(app, RadminVpnService.ACTION_CONNECT)
    }

    override suspend fun disconnect() {
        RadminVpnService.send(app, RadminVpnService.ACTION_DISCONNECT)
    }

    override suspend fun retryInterface() {
        if (engine() == null) return push(text(R.string.error_not_connected), true)
        RadminVpnService.send(app, RadminVpnService.ACTION_RETRY_INTERFACE)
    }

    override suspend fun join(name: String, password: CharArray?) {
        try {
            val result = await { e, done ->
                if (password == null) e.join(name, null, done) else e.join(name, password.copyOf(), done)
            }
            reportJoin(name, result)
        } finally {
            password?.fill('\u0000')
        }
    }

    private fun reportJoin(name: String, result: CommandResult) {
        when (result) {
            is CommandResult.Network -> when (val o = result.outcome) {
                is NetworkOperation.Outcome.Joined -> {
                    val networkIds = setOf(o.network.networkId)
                    if (o.pendingApproval) {
                        push(text(R.string.join_pending, name), networkIds = networkIds)
                    } else {
                        push(text(R.string.join_done, name), networkIds = networkIds)
                    }
                }
                is NetworkOperation.Outcome.Created ->
                    push(text(R.string.join_done, name), networkIds = setOf(o.network.networkId))
                is NetworkOperation.Outcome.Removed -> Unit
            }
            is CommandResult.Failed -> push(text(R.string.join_failed, name, result.message), true)
            else -> Unit
        }
    }

    override suspend fun ping(rid: Long): Double? =
        (await { engine, done -> engine.ping(rid, done) } as? CommandResult.Rtt)?.millis

    override suspend fun leaveNetwork(networkId: String) {
        val name = EngineHost.state.value.networks.firstOrNull { it.networkId == networkId }?.name ?: networkId
        when (val r = await { e, done -> e.leave(networkId, done) }) {
            is CommandResult.Failed -> push(text(R.string.leave_failed, name, r.message), true, setOf(networkId))
            else -> push(text(R.string.leave_done, name), networkIds = setOf(networkId))
        }
    }

    override suspend fun togglePinnedNetwork(networkId: String) {
        val saved = preferenceWrites.update(
            _pinnedNetworks,
            prefs::savePinnedNetworks,
            { current -> if (networkId in current) current - networkId else current + networkId },
        ) != null
        if (!saved) push(text(R.string.preferences_save_failed), true)
    }

    override suspend fun saveSettings(next: AppSettings) {
        val change = preferenceWrites.update(
            _settings,
            prefs::saveSettings,
            { next.normalized() },
            { EngineHost.updateConfig(RadminVpnService.engineConfig(it)) },
        ) ?: return push(text(R.string.preferences_save_failed), true)
        val previous = change.previous
        val normalized = change.current
        push(text(R.string.settings_saved))
        if (previous.nodeName != normalized.nodeName && engine() != null) {
            // Same as the daemon's Rename: keep the identity, reconnect with the new name.
            push(text(R.string.rename_reconnecting))
            // The service restarts the engine itself, so its watcher cannot tear down the new one.
            RadminVpnService.send(app, RadminVpnService.ACTION_RECONNECT)
        }
    }

    override suspend fun resetIdentity() {
        withContext(Dispatchers.IO) {
            EngineHost.stop()
            EngineHost.identityStore(app).clear()
        }
        RadminVpnService.send(app, RadminVpnService.ACTION_DISCONNECT)
        push(text(R.string.identity_reset_done))
    }
}

/** Pure mapping from [EngineState] to the UI model (unit-tested). */
object SnapshotMapper {
    fun map(state: EngineState, interfaceReady: Boolean, interfaceError: String?): Snapshot = Snapshot(
        vip = state.vip?.let { Ip.format(it) },
        networks = state.networks.map { n ->
            NetworkInfo(
                name = n.name,
                networkId = n.networkId,
                memberCount = n.memberCount,
                ownRole = memberRole(n.ownRole),
                pendingApproval = n.ownRole == 0L,
                members = state.peers
                    .filter { n.networkId in it.networkIds }
                    .map { p ->
                        NetworkMember(
                            rid = p.rid,
                            name = p.name,
                            vip = Ip.format(p.vip),
                            online = p.link == LinkState.CONNECTED,
                            role = memberRole(p.roles[n.networkId]),
                        )
                    }
                    .sortedWith(compareByDescending<NetworkMember> { it.online }.thenBy { it.name.lowercase() }),
            )
        },
        interfaceReady = interfaceReady,
        interfaceError = interfaceError,
        rid = state.rid,
        nodeName = state.nodeName,
    )

    private fun memberRole(role: Long?): MemberRole = when (role) {
        2L -> MemberRole.ADMIN
        1L -> MemberRole.MEMBER
        0L -> MemberRole.PENDING
        else -> MemberRole.UNKNOWN
    }

    fun status(state: EngineState, running: Boolean): ConnectionStatus = when (state.phase) {
        EngineState.Phase.STOPPED -> ConnectionStatus(com.rozsazoltan.radminvpn.model.ConnectionPhase.IDLE, "", connected = false)
        EngineState.Phase.PROVISIONING -> ConnectionStatus(com.rozsazoltan.radminvpn.model.ConnectionPhase.PROVISIONING, "", connected = running)
        EngineState.Phase.CONNECTING, EngineState.Phase.RECONNECTING ->
            ConnectionStatus(com.rozsazoltan.radminvpn.model.ConnectionPhase.CONNECTING, state.error.orEmpty(), connected = running)
        EngineState.Phase.ONLINE -> ConnectionStatus(com.rozsazoltan.radminvpn.model.ConnectionPhase.CONNECTED, "", connected = true)
        EngineState.Phase.ERROR -> ConnectionStatus(com.rozsazoltan.radminvpn.model.ConnectionPhase.ERROR, state.error.orEmpty(), connected = false)
    }
}
