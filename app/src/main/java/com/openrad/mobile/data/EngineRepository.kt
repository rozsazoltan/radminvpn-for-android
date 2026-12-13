package com.openrad.mobile.data

import android.content.Context
import com.openrad.mobile.R
import com.openrad.mobile.engine.CommandResult
import com.openrad.mobile.engine.Engine
import com.openrad.mobile.engine.EngineState
import com.openrad.mobile.engine.NetworkOperation
import com.openrad.mobile.model.ActivityEvent
import com.openrad.mobile.model.AppSettings
import com.openrad.mobile.model.ConnectionStatus
import com.openrad.mobile.model.Snapshot
import com.openrad.mobile.vpn.EngineHost
import com.openrad.mobile.vpn.OpenRadVpnService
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
 * foreground [OpenRadVpnService]. Settings persist separately from the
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
            EngineHost.events.collect { push(it.message, it.error) }
        }
        if (prefs.hasCorruptValues()) push(app.getString(R.string.preferences_repaired), true)
    }

    private fun push(text: String, isError: Boolean = false) {
        _activity.update { (listOf(ActivityEvent(ids.getAndIncrement(), text, isError)) + it).take(40) }
    }

    private fun engine(): Engine? = EngineHost.engine?.takeIf { it.isRunning }

    private suspend fun await(block: (Engine, (CommandResult) -> Unit) -> Unit): CommandResult {
        val e = engine() ?: return CommandResult.Failed(app.getString(R.string.error_not_connected))
        val deferred = CompletableDeferred<CommandResult>()
        block(e) { deferred.complete(it) }
        return deferred.await()
    }

    override suspend fun connect() {
        OpenRadVpnService.send(app, OpenRadVpnService.ACTION_CONNECT)
    }

    override suspend fun disconnect() {
        OpenRadVpnService.send(app, OpenRadVpnService.ACTION_DISCONNECT)
    }

    override suspend fun retryInterface() {
        if (engine() == null) return push(app.getString(R.string.error_not_connected), true)
        OpenRadVpnService.send(app, OpenRadVpnService.ACTION_RETRY_INTERFACE)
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
                is NetworkOperation.Outcome.Joined -> if (o.pendingApproval) {
                    push(app.getString(R.string.join_pending, name))
                } else {
                    push(app.getString(R.string.join_done, name))
                }
                is NetworkOperation.Outcome.Created -> push(app.getString(R.string.join_done, name))
                is NetworkOperation.Outcome.Removed -> Unit
            }
            is CommandResult.Failed -> push(app.getString(R.string.join_failed, name, result.message), true)
            else -> Unit
        }
    }

    override suspend fun leaveNetwork(networkId: String) {
        val name = EngineHost.state.value.networks.firstOrNull { it.networkId == networkId }?.name ?: networkId
        when (val r = await { e, done -> e.leave(networkId, done) }) {
            is CommandResult.Failed -> push(app.getString(R.string.leave_failed, name, r.message), true)
            else -> push(app.getString(R.string.leave_done, name))
        }
    }

    override suspend fun saveSettings(next: AppSettings) {
        val change = preferenceWrites.update(
            _settings,
            prefs::saveSettings,
            { next.normalized() },
            { EngineHost.updateConfig(OpenRadVpnService.engineConfig(it)) },
        ) ?: return push(app.getString(R.string.preferences_save_failed), true)
        val previous = change.previous
        val normalized = change.current
        push(app.getString(R.string.settings_saved))
        if (previous.nodeName != normalized.nodeName && engine() != null) {
            // Same as the daemon's Rename: keep the identity, reconnect with the new name.
            push(app.getString(R.string.rename_reconnecting))
            // The service restarts the engine itself, so its watcher cannot tear down the new one.
            OpenRadVpnService.send(app, OpenRadVpnService.ACTION_RECONNECT)
        }
    }

    override suspend fun resetIdentity() {
        withContext(Dispatchers.IO) {
            EngineHost.stop()
            EngineHost.identityStore(app).clear()
        }
        OpenRadVpnService.send(app, OpenRadVpnService.ACTION_DISCONNECT)
        push(app.getString(R.string.identity_reset_done))
    }
}

/** Pure mapping from [EngineState] to the UI model (unit-tested). */
object SnapshotMapper {
    fun map(state: EngineState, interfaceReady: Boolean, interfaceError: String?): Snapshot = Snapshot(
        vip = state.vip?.let { com.openrad.mobile.engine.Ip.format(it) },
        networks = state.networks.map { n ->
            com.openrad.mobile.model.NetworkInfo(
                name = n.name,
                networkId = n.networkId,
                memberCount = n.memberCount,
                ownRole = when (n.ownRole) {
                    2L -> com.openrad.mobile.model.MemberRole.ADMIN
                    1L -> com.openrad.mobile.model.MemberRole.MEMBER
                    0L -> com.openrad.mobile.model.MemberRole.PENDING
                    else -> com.openrad.mobile.model.MemberRole.UNKNOWN
                },
                pendingApproval = n.ownRole == 0L,
            )
        },
        interfaceReady = interfaceReady,
        interfaceError = interfaceError,
        rid = state.rid,
        nodeName = state.nodeName,
    )

    fun status(state: EngineState, running: Boolean): ConnectionStatus = when (state.phase) {
        EngineState.Phase.STOPPED -> ConnectionStatus(com.openrad.mobile.model.ConnectionPhase.IDLE, "", connected = false)
        EngineState.Phase.PROVISIONING -> ConnectionStatus(com.openrad.mobile.model.ConnectionPhase.PROVISIONING, "", connected = running)
        EngineState.Phase.CONNECTING, EngineState.Phase.RECONNECTING ->
            ConnectionStatus(com.openrad.mobile.model.ConnectionPhase.CONNECTING, state.error.orEmpty(), connected = running)
        EngineState.Phase.ONLINE -> ConnectionStatus(com.openrad.mobile.model.ConnectionPhase.CONNECTED, "", connected = true)
        EngineState.Phase.ERROR -> ConnectionStatus(com.openrad.mobile.model.ConnectionPhase.ERROR, state.error.orEmpty(), connected = false)
    }
}
