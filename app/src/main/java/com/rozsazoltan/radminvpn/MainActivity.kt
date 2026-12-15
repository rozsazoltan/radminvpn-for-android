package com.rozsazoltan.radminvpn

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rozsazoltan.radminvpn.model.ConnectionPhase
import com.rozsazoltan.radminvpn.navigation.Destination
import com.rozsazoltan.radminvpn.ui.AppViewModel
import com.rozsazoltan.radminvpn.ui.screens.ConnectScreen
import com.rozsazoltan.radminvpn.ui.screens.SettingsScreen
import com.rozsazoltan.radminvpn.ui.theme.RadminVpnTheme
import com.rozsazoltan.radminvpn.util.localizedContext

class MainActivity : ComponentActivity() {
    private lateinit var vm: AppViewModel
    private var pendingConnect by mutableStateOf(false)

    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        // A cancelled consent dialog leaves the app idle; the next Connect asks again.
        if (result.resultCode == Activity.RESULT_OK) vm.connect()
    }

    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun requestConnect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val consent = VpnService.prepare(this)
        if (consent != null) vpnConsent.launch(consent) else vm.connect()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingConnect = intent?.getBooleanExtra(EXTRA_CONNECT, false) == true
        intent?.removeExtra(EXTRA_CONNECT)
        setContent {
            vm = viewModel(factory = AppViewModel.factory(application))
            val settings by vm.settings.collectAsStateWithLifecycle()
            val status by vm.status.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) {
                // Auto-connect only when the VPN consent already exists; never prompt unexpectedly.
                if (!pendingConnect && settings.autoConnect && status.phase == ConnectionPhase.IDLE &&
                    VpnService.prepare(this@MainActivity) == null
                ) {
                    vm.connect()
                }
            }
            LaunchedEffect(pendingConnect) {
                if (pendingConnect) {
                    pendingConnect = false
                    requestConnect()
                }
            }
            Localized(settings.language) {
                RadminVpnTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        val nav = rememberNavController()
                        NavHost(
                            navController = nav,
                            startDestination = Destination.Connect.route,
                        ) {
                            composable(Destination.Connect.route) {
                                ConnectScreen(
                                    vm,
                                    onConnect = ::requestConnect,
                                    onSettings = {
                                        nav.navigate(Destination.Settings.route) { launchSingleTop = true }
                                    },
                                )
                            }
                            composable(Destination.Settings.route) {
                                SettingsScreen(vm, onBack = { nav.popBackStack() })
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_CONNECT, false)) {
            intent.removeExtra(EXTRA_CONNECT)
            pendingConnect = true
        }
    }

    companion object {
        const val EXTRA_CONNECT = "com.rozsazoltan.radminvpn.EXTRA_CONNECT"
    }
}

/** Applies the in-app language (en/pt/ru/vi/zh or system) without recreating the activity. */
@Composable
private fun Localized(language: String, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val configuration = LocalConfiguration.current
    val context = remember(base, configuration, language) {
        val localized = localizedContext(base, language)
        if (localized === base) {
            base
        } else {
            object : ContextWrapper(base) {
                override fun getResources(): Resources = localized.resources
            } as Context
        }
    }
    CompositionLocalProvider(
        LocalContext provides context,
        LocalConfiguration provides context.resources.configuration,
        content = content,
    )
}
