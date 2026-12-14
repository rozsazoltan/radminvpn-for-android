package com.rozsazoltan.radminvpn.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rozsazoltan.radminvpn.R
import com.rozsazoltan.radminvpn.engine.Protocol
import com.rozsazoltan.radminvpn.model.AppSettings
import com.rozsazoltan.radminvpn.ui.AppViewModel
import com.rozsazoltan.radminvpn.ui.theme.Muted
import com.rozsazoltan.radminvpn.ui.theme.Red
import com.rozsazoltan.radminvpn.ui.theme.Surface

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val current by vm.settings.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    var name by remember(current.nodeName) { mutableStateOf(current.nodeName) }
    var langMenu by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var showNotices by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    val nameValid = runCatching { Protocol.validateNodeName(name.trim()) }.isSuccess

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle(stringResource(R.string.settings_device_name), Modifier.padding(top = 16.dp)) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.settings_device_name)) },
                        singleLine = true,
                        isError = !nameValid,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.settings_rename_note), style = MaterialTheme.typography.bodySmall, color = Muted)
                    Button(
                        enabled = nameValid && name.trim() != current.nodeName,
                        onClick = { vm.saveSettings(current.copy(nodeName = name.trim())) },
                    ) { Text(stringResource(R.string.settings_save)) }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.settings_language)) }
        item {
            OutlinedButton(onClick = { langMenu = true }) { Text(langLabel(current.language)) }
            DropdownMenu(expanded = langMenu, onDismissRequest = { langMenu = false }) {
                AppSettings.LANGUAGES.forEach { code ->
                    DropdownMenuItem(text = { Text(langLabel(code)) }, onClick = {
                        vm.saveSettings(current.copy(language = code))
                        langMenu = false
                    })
                }
            }
        }

        item { SectionTitle(stringResource(R.string.settings_connection)) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Toggle(stringResource(R.string.settings_autoconnect), current.autoConnect) {
                        vm.saveSettings(current.copy(autoConnect = it))
                    }
                    Toggle(stringResource(R.string.settings_autoreconnect), current.autoReconnect) {
                        vm.saveSettings(current.copy(autoReconnect = it))
                    }
                    Toggle(stringResource(R.string.settings_force_relay), current.forceRelay) {
                        vm.saveSettings(current.copy(forceRelay = it))
                    }
                    Toggle(stringResource(R.string.settings_start_on_boot), current.startOnBoot) {
                        vm.saveSettings(current.copy(startOnBoot = it))
                    }
                    RangeRow(
                        label = stringResource(R.string.settings_max_attempts),
                        value = current.reconnectAttempts,
                        range = 1..10,
                        onChange = { vm.saveSettings(current.copy(reconnectAttempts = it)) },
                    )
                    RangeRow(
                        label = stringResource(R.string.settings_retry_delay),
                        value = current.reconnectBaseDelaySeconds,
                        range = 1..30,
                        onChange = { vm.saveSettings(current.copy(reconnectBaseDelaySeconds = it)) },
                    )
                }
            }
        }

        item { SectionTitle(stringResource(R.string.settings_identity)) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val rid = snapshot.rid?.let(java.lang.Long::toUnsignedString)
                    if (rid != null) {
                        Text(
                            stringResource(R.string.identity_summary, rid, snapshot.vip ?: "-"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(stringResource(R.string.identity_none), style = MaterialTheme.typography.bodyMedium, color = Muted)
                    }
                    OutlinedButton(onClick = { confirmReset = true }) {
                        Text(stringResource(R.string.settings_reset), color = Red)
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.settings_about)) }
        item {
            val context = LocalContext.current
            val uriHandler = LocalUriHandler.current
            val legal = remember { plainNotice(readAsset(context, "LEGAL.md")) }
            val packageInfo = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            }
            val versionName = packageInfo?.versionName
            val versionCode = packageInfo?.let { PackageInfoCompat.getLongVersionCode(it) }?.toString()
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.about_description), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        legal.ifBlank { stringResource(R.string.about_legal_unavailable) },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                    OutlinedButton(onClick = { showLicense = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.about_license))
                    }
                    OutlinedButton(onClick = { showNotices = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.settings_third_party_notices))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { runCatching { uriHandler.openUri(SOURCE_URL) } },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.about_source)) }
                        TextButton(
                            onClick = { runCatching { uriHandler.openUri(ISSUES_URL) } },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.about_issues)) }
                    }
                    Text(
                        stringResource(R.string.version_label, versionName ?: "-"),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                    Text(
                        stringResource(R.string.about_version_code, versionCode ?: "-"),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.settings_reset_confirm_title)) },
            text = { Text(stringResource(R.string.settings_reset_confirm_desc)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.resetIdentity()
                    confirmReset = false
                }) { Text(stringResource(R.string.settings_reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (showNotices) {
        val context = LocalContext.current
        val notice = remember { plainNotice(readAsset(context, "THIRD_PARTY_NOTICES.md")) }
        LegalDialog(
            title = stringResource(R.string.settings_third_party_notices),
            content = notice,
            fallback = stringResource(R.string.third_party_notices_unavailable),
            onDismiss = { showNotices = false },
        )
    }

    if (showLicense) {
        val context = LocalContext.current
        val license = remember { plainNotice(readAsset(context, "LICENSE")) }
        LegalDialog(
            title = stringResource(R.string.about_license),
            content = license,
            fallback = stringResource(R.string.about_license_unavailable),
            onDismiss = { showLicense = false },
        )
    }
}

private const val SOURCE_URL = "https://github.com/rozsazoltan/radminvpn-for-android"
private const val ISSUES_URL = "$SOURCE_URL/issues"

@Composable
private fun LegalDialog(title: String, content: String, fallback: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(
                content.ifBlank { fallback },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

private fun readAsset(context: android.content.Context, name: String): String = runCatching {
    context.assets.open(name).bufferedReader().use { it.readText() }
}.getOrDefault("")

private fun plainNotice(markdown: String): String = markdown.lineSequence()
    .map { it.removePrefix("## ").removePrefix("# ") }
    .joinToString("\n")

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = modifier)
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RangeRow(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Text(stringResource(R.string.settings_slider_value, label, local.toInt()))
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChange(local.toInt().coerceIn(range.first, range.last)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
    }
}

@Composable
private fun langLabel(code: String): String = when (code) {
    "en" -> stringResource(R.string.lang_en)
    "pt" -> stringResource(R.string.lang_pt)
    "ru" -> stringResource(R.string.lang_ru)
    "vi" -> stringResource(R.string.lang_vi)
    "zh" -> stringResource(R.string.lang_zh)
    else -> stringResource(R.string.lang_system)
}
