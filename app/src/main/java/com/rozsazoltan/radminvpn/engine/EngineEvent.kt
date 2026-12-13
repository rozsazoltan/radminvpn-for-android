package com.rozsazoltan.radminvpn.engine

/**
 * Structured engine notifications. The engine stays free of Android resources;
 * the UI maps each event to a localized string. [legacy] keeps the original
 * English text for tests and logs.
 */
sealed class EngineEvent(val error: Boolean) {
    data object WifiDirect : EngineEvent(false)
    data object WifiRelayOnly : EngineEvent(false)
    data object Registering : EngineEvent(false)
    data object Registered : EngineEvent(false)
    data class Online(val vip: String) : EngineEvent(false)
    data class Redirected(val host: String) : EngineEvent(false)
    data class RegistrationFailed(val detail: String) : EngineEvent(true)
    data class ConnectionFailed(val detail: String) : EngineEvent(true)
    data class ConnectionLost(val detail: String) : EngineEvent(true)
    data object RelayDisabled : EngineEvent(true)
    data class PeerConnected(val name: String, val transport: String, val incoming: Boolean) : EngineEvent(false)
    data class PeerIssue(val name: String, val detail: String) : EngineEvent(true)

    fun legacy(): String = when (this) {
        WifiDirect -> "Wi-Fi network: direct paths enabled."
        WifiRelayOnly -> "Not on Wi-Fi: direct paths disabled, relay only."
        Registering -> "Registering this device…"
        Registered -> "Device registered."
        is Online -> "Online as $vip."
        is Redirected -> "Server redirected the session to $host."
        is RegistrationFailed -> detail
        is ConnectionFailed -> "Connection failed: $detail"
        is ConnectionLost -> "Connection lost: $detail. Retrying…"
        RelayDisabled -> "Relay requests for incoming peers disabled after a service refusal"
        is PeerConnected -> "$name: connected · $transport${if (incoming) " (incoming)" else ""}"
        is PeerIssue -> "$name: $detail"
    }
}
