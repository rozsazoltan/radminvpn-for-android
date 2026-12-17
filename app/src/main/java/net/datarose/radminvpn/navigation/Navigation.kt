package net.datarose.radminvpn.navigation

sealed class Destination(val route: String) {
    data object Connect : Destination("connect")
    data object Settings : Destination("settings")
}
