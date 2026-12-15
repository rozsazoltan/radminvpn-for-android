package com.rozsazoltan.radminvpn.model

/** Mirrors `protocol.rs::Network`. networkId is a 16-byte hex string. */
data class NetworkInfo(
    val name: String,
    val networkId: String,
    val memberCount: Int = 0,
    val ownRole: MemberRole = MemberRole.MEMBER,
    val pendingApproval: Boolean = false,
    val members: List<NetworkMember> = emptyList(),
)

data class NetworkMember(
    val rid: Long,
    val name: String,
    val vip: String,
    val online: Boolean,
    val role: MemberRole = MemberRole.UNKNOWN,
)

enum class MemberRole {
    MEMBER,
    ADMIN,
    PENDING,
    UNKNOWN,
}

/** Immutable engine snapshot used by the UI. */
data class Snapshot(
    val vip: String? = null,
    val networks: List<NetworkInfo> = emptyList(),
    val interfaceReady: Boolean = false,
    val interfaceError: String? = null,
    val rid: Long? = null,
    val nodeName: String? = null,
)

/** Connection phase. Mirrors `backend.rs::Phase`. */
enum class ConnectionPhase {
    IDLE,
    PROVISIONING,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR,
    RESETTING,
}

data class ConnectionStatus(
    val phase: ConnectionPhase = ConnectionPhase.IDLE,
    val message: String = "",
    val connected: Boolean = false,
)

data class ActivityEvent(
    val id: Long,
    val text: String,
    val isError: Boolean = false,
    val networkIds: Set<String> = emptySet(),
)

/** User-facing settings driven by the Connect and Settings screens. */
data class AppSettings(
    val language: String = "system",
    val autoConnect: Boolean = true,
    val autoReconnect: Boolean = true,
    val reconnectAttempts: Int = 3,
    val reconnectBaseDelaySeconds: Int = 2,
    /** Blank follows the phone's own name; see `PreferencesStore.settings()`. */
    val nodeName: String = "",
    val forceRelay: Boolean = false,
    val startOnBoot: Boolean = false,
    val updateChannel: String = "stable",
) {
    /** Ranges preserved from `storage.rs::Settings`. */
    fun normalized(): AppSettings = copy(
        reconnectAttempts = reconnectAttempts.coerceIn(1, 10),
        reconnectBaseDelaySeconds = reconnectBaseDelaySeconds.coerceIn(1, 30),
        language = if (language in LANGUAGES) language else "system",
        nodeName = nodeName.trim(),
        updateChannel = if (updateChannel in UPDATE_CHANNELS) updateChannel else "stable",
    )

    companion object {
        val LANGUAGES = listOf("system", "en", "de", "fr", "hu", "it", "ja", "ko", "pl", "pt", "ro", "ru", "sr", "es", "vi", "zh")
        val UPDATE_CHANNELS = listOf("stable", "prerelease")
    }
}
