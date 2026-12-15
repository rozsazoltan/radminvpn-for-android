package com.rozsazoltan.radminvpn.vpn

/**
 * Tracks which underlying non-VPN network should carry engine traffic.
 * Higher scores win; ties use the stable string form of the network id.
 */
internal class NetworkSelection<T : Any> {
    private var selected: T? = null

    val current: T? get() = selected

    /** Replaces the tracked networks and returns true when the selected network changed. */
    fun replace(entries: Map<T, Int>): Boolean {
        val next = entries.entries.maxWithOrNull(
            compareBy<Map.Entry<T, Int>>({ it.value }, { it.key.toString() }),
        )?.key
        if (next == selected) return false
        selected = next
        return true
    }
}
