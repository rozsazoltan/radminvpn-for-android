package com.rozsazoltan.radminvpn

import android.app.Application
import com.rozsazoltan.radminvpn.vpn.RadminVpnService

class RadminVpnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RadminVpnService.ensureChannel(this)
    }
}
