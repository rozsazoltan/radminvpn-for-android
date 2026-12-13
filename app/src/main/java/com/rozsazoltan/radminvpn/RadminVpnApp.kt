package com.rozsazoltan.radminvpn

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.rozsazoltan.radminvpn.R

class RadminVpnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val channelId = getString(R.string.vpn_channel_id)
        val name = getString(R.string.vpn_channel_name)
        val channel = NotificationChannel(channelId, name, NotificationManager.IMPORTANCE_LOW)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }
}
