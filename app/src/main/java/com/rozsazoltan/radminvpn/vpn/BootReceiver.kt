package com.rozsazoltan.radminvpn.vpn

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.app.NotificationCompat
import com.rozsazoltan.radminvpn.MainActivity
import com.rozsazoltan.radminvpn.R
import com.rozsazoltan.radminvpn.data.EncryptedIdentityStore
import com.rozsazoltan.radminvpn.data.PreferencesStore
import com.rozsazoltan.radminvpn.util.localizedContext

enum class BootAction {
    START,
    ASK_CONSENT,
    NONE,
}

object BootPolicy {
    fun decide(enabled: Boolean, hasIdentity: Boolean, consentGranted: Boolean): BootAction = when {
        !enabled || !hasIdentity -> BootAction.NONE
        consentGranted -> BootAction.START
        else -> BootAction.ASK_CONSENT
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        Thread {
            try {
                val app = context.applicationContext
                val settings = PreferencesStore(app).settings()
                val hasIdentity = runCatching { EncryptedIdentityStore(app).load() != null }.getOrDefault(false)
                val consentGranted = VpnService.prepare(app) == null
                when (BootPolicy.decide(settings.startOnBoot, hasIdentity, consentGranted)) {
                    BootAction.START -> RadminVpnService.send(app, RadminVpnService.ACTION_CONNECT)
                    BootAction.ASK_CONSENT -> notifyPermissionNeeded(app, settings.language)
                    BootAction.NONE -> Unit
                }
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun notifyPermissionNeeded(context: Context, language: String) {
        RadminVpnService.ensureChannel(context)
        val localized = localizedContext(context, language)
        val open = PendingIntent.getActivity(
            context,
            3,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(localized, localized.getString(R.string.vpn_channel_id))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(localized.getString(R.string.vpn_active))
            .setContentText(localized.getString(R.string.notification_boot_permission_needed))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(BOOT_NOTIFICATION_ID, notification)
        }
    }

    private companion object {
        const val BOOT_NOTIFICATION_ID = 42
    }
}
