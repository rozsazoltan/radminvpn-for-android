package com.rozsazoltan.radminvpn.util

import android.content.Context
import android.os.Build
import android.provider.Settings

/**
 * Name the phone shows in Android settings, used as the default Radmin VPN
 * device name. Falls back to the hardware model when the setting is blank.
 */
fun deviceName(context: Context): String {
    val configured = runCatching {
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
    }.getOrNull()
    return configured?.trim()?.takeIf { it.isNotEmpty() }
        ?: Build.MODEL.trim().ifEmpty { "Android" }
}
