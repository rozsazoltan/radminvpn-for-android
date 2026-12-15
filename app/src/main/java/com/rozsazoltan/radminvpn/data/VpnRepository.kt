package com.rozsazoltan.radminvpn.data

import com.rozsazoltan.radminvpn.model.ActivityEvent
import com.rozsazoltan.radminvpn.model.AppSettings
import com.rozsazoltan.radminvpn.model.ConnectionStatus
import com.rozsazoltan.radminvpn.model.Snapshot
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract between the UI and the VPN engine.
 *
 * [EngineRepository] connects the UI to the real Kotlin engine (via `EngineHost`
 * and `RadminVpnService`). The UI only talks to this interface.
 */
interface VpnRepository {
    val snapshot: StateFlow<Snapshot>
    val status: StateFlow<ConnectionStatus>
    val activity: StateFlow<List<ActivityEvent>>
    val settings: StateFlow<AppSettings>
    val pinnedNetworks: StateFlow<Set<String>>

    suspend fun connect()
    suspend fun disconnect()
    suspend fun retryInterface()

    /** [password] is null for a network without a password; the repository zeroes it after use. */
    suspend fun join(name: String, password: CharArray?)
    suspend fun leaveNetwork(networkId: String)
    suspend fun togglePinnedNetwork(networkId: String)
    suspend fun ping(rid: Long): Double?

    suspend fun saveSettings(next: AppSettings)
    suspend fun resetIdentity()
}
