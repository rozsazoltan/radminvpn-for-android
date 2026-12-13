package com.rozsazoltan.radminvpn.util

/** Validation mirrored from `network::validate_name`: 1-255 UTF-16 units, non-empty, no control chars. */
fun validateNetworkName(name: String): Boolean {
    if (name.length !in 1..255 || name.isBlank()) return false
    if (name.any { it.isISOControl() }) return false
    return true
}

/** Network password: 6-256 chars, no control chars. Never persist. */
fun validateNetworkPassword(password: String): Boolean {
    if (password.length !in 6..256) return false
    if (password.any { it.isISOControl() }) return false
    return true
}
