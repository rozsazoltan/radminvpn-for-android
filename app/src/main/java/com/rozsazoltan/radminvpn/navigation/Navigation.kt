package com.rozsazoltan.radminvpn.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Destination(val route: String, val icon: ImageVector) {
    data object Connect : Destination("connect", Icons.Filled.PowerSettingsNew)
    data object Settings : Destination("settings", Icons.Filled.Settings)

    companion object {
        val all = listOf(Connect, Settings)
    }
}
