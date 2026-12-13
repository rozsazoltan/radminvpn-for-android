package com.openrad.mobile.data

import com.openrad.mobile.model.ActivityEvent
import com.openrad.mobile.model.AppSettings
import com.openrad.mobile.model.ConnectionStatus
import com.openrad.mobile.model.Snapshot
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract between the UI and the VPN engine.
 *
 * [EngineRepository] connects the UI to the real Kotlin engine (via `EngineHost`
 * and `OpenRadVpnService`). The UI only talks to this interface.
 */
interface VpnRepository {
    val snapshot: StateFlow<Snapshot>
    val status: StateFlow<ConnectionStatus>
    val activity: StateFlow<List<ActivityEvent>>
    val settings: StateFlow<AppSettings>

    suspend fun connect()
    suspend fun disconnect()
    suspend fun retryInterface()

    /** [password] is null for a network without a password; the repository zeroes it after use. */
    suspend fun join(name: String, password: CharArray?)
    suspend fun leaveNetwork(networkId: String)

    suspend fun saveSettings(next: AppSettings)
    suspend fun resetIdentity()
}
