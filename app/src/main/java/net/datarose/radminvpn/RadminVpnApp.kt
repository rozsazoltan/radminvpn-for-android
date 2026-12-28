package net.datarose.radminvpn

import android.app.Application
import net.datarose.radminvpn.vpn.RadminVpnService

class RadminVpnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RadminVpnService.ensureChannel(this)
    }
}
