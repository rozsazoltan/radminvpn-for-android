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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rozsazoltan.radminvpn.R
import com.rozsazoltan.radminvpn.engine.Protocol
import com.rozsazoltan.radminvpn.model.AppSettings
import com.rozsazoltan.radminvpn.ui.AppViewModel
import com.rozsazoltan.radminvpn.update.ReleaseInfo
import com.rozsazoltan.radminvpn.update.UpdateChannel
import com.rozsazoltan.radminvpn.update.UpdateDecision
import com.rozsazoltan.radminvpn.update.UpdateError
import com.rozsazoltan.radminvpn.update.UpdateState
import com.rozsazoltan.radminvpn.ui.theme.Muted
import com.rozsazoltan.radminvpn.ui.theme.Red
import com.rozsazoltan.radminvpn.ui.theme.Surface
import com.rozsazoltan.radminvpn.util.languageMatches

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val current by vm.settings.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    var name by remember(current.nodeName) { mutableStateOf(current.nodeName) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var showNotices by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    val update by vm.updateState.collectAsStateWithLifecycle()
    var confirmPreview by remember { mutableStateOf(false) }
    var prInput by remember { mutableStateOf("") }
    val busy = update is UpdateState.Checking
    val uriHandler = LocalUriHandler.current
    val nameValid = runCatching { Protocol.validateNodeName(name.trim()) }.isSuccess

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.titleLarge)
            }
        }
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
            OutlinedButton(onClick = { showLanguagePicker = true }) { Text(langLabel(current.language)) }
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

        item { SectionTitle(stringResource(R.string.settings_updates)) }
        item {
            val channel = UpdateChannel.from(current.updateChannel)
            Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (channel == UpdateChannel.STABLE) {
                        Text(
                            stringResource(R.string.update_channel_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                        TextButton(enabled = !busy, onClick = { confirmPreview = true }) {
                            Text(stringResource(R.string.update_preview_link), color = Muted)
                        }
                    } else {
                        Text(
                            stringResource(R.string.update_preview_active),
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                        TextButton(enabled = !busy, onClick = {
                            vm.saveSettings(current.copy(updateChannel = UpdateChannel.STABLE.key))
                            vm.resetUpdateState()
                            prInput = ""
                        }) {
                            Text(stringResource(R.string.update_switch_stable), color = Muted)
                        }
                    }
                    Button(
                        enabled = !busy,
                        onClick = { vm.checkForUpdates(current.updateChannel) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(if (update is UpdateState.Checking) R.string.update_checking else R.string.update_check))
                    }
                    UpdateStatus(update, onOpen = { release -> runCatching { uriHandler.openUri(release.htmlUrl) } })
                    if (channel == UpdateChannel.PRERELEASE) {
                        Text(stringResource(R.string.update_pr_title), style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = prInput,
                            onValueChange = { value ->
                                prInput = value.filter(Char::isDigit).take(9)
                                if ((update as? UpdateState.Failed)?.prNumber != null) vm.resetUpdateState()
                            },
                            label = { Text(stringResource(R.string.update_pr_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            enabled = !busy && (prInput.toIntOrNull() ?: 0) > 0,
                            onClick = { prInput.toIntOrNull()?.takeIf { it > 0 }?.let(vm::checkPr) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.update_pr_button)) }
                        Text(
                            stringResource(R.string.update_pr_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.settings_about)) }
        item {
            val context = LocalContext.current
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

    if (showLanguagePicker) {
        LanguagePickerDialog(
            current = current.language,
            onSelect = { code ->
                vm.saveSettings(current.copy(language = code))
                showLanguagePicker = false
            },
            onDismiss = { showLanguagePicker = false },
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

    if (confirmPreview) {
        AlertDialog(
            onDismissRequest = { confirmPreview = false },
            title = { Text(stringResource(R.string.update_preview_title)) },
            text = { Text(stringResource(R.string.update_preview_desc)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.saveSettings(current.copy(updateChannel = UpdateChannel.PRERELEASE.key))
                    vm.resetUpdateState()
                    confirmPreview = false
                }) { Text(stringResource(R.string.update_enable_previews)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmPreview = false }) {
                    Text(stringResource(R.string.update_keep_stable))
                }
            },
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
private fun LanguagePickerDialog(current: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val options = AppSettings.LANGUAGES.map { it to langLabel(it) }
    val filtered = options.filter { (code, native) -> languageMatches(code, native, query) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.language_search_hint)) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    if (filtered.isEmpty()) {
                        Text(
                            stringResource(R.string.language_no_results),
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        filtered.forEach { (code, label) ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .selectable(selected = code == current, onClick = { onSelect(code) })
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = code == current, onClick = null)
                                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

@Composable
private fun langLabel(code: String): String = when (code) {
    "en" -> stringResource(R.string.lang_en)
    "pt" -> stringResource(R.string.lang_pt)
    "ru" -> stringResource(R.string.lang_ru)
    "vi" -> stringResource(R.string.lang_vi)
    "zh" -> stringResource(R.string.lang_zh)
    "hu" -> stringResource(R.string.lang_hu)
    "ro" -> stringResource(R.string.lang_ro)
    "pl" -> stringResource(R.string.lang_pl)
    "de" -> stringResource(R.string.lang_de)
    "sr" -> stringResource(R.string.lang_sr)
    "es" -> stringResource(R.string.lang_es)
    "fr" -> stringResource(R.string.lang_fr)
    "it" -> stringResource(R.string.lang_it)
    "ja" -> stringResource(R.string.lang_ja)
    "ko" -> stringResource(R.string.lang_ko)
    else -> stringResource(R.string.lang_system)
}

@Composable
private fun UpdateStatus(state: UpdateState, onOpen: (ReleaseInfo) -> Unit) {
    when (state) {
        UpdateState.Idle, UpdateState.Checking -> Unit
        is UpdateState.Checked -> when (state.decision) {
            UpdateDecision.UP_TO_DATE -> Text(
                stringResource(R.string.update_up_to_date),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
            UpdateDecision.INSTALLED_NEWER -> Text(
                stringResource(R.string.update_installed_newer, state.release.versionName),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
            UpdateDecision.AVAILABLE -> {
                Text(stringResource(R.string.update_available, state.release.versionName), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { onOpen(state.release) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.update_open_release))
                }
            }
        }
        is UpdateState.PrReady -> {
            Text(stringResource(R.string.update_pr_available, state.prNumber), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { onOpen(state.release) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.update_open_release))
            }
        }
        is UpdateState.Failed -> Text(
            updateErrorText(state),
            style = MaterialTheme.typography.bodySmall,
            color = Red,
        )
    }
}

@Composable
private fun updateErrorText(state: UpdateState.Failed): String {
    val prNumber = state.prNumber
    if (state.error == UpdateError.NOT_FOUND && prNumber != null) {
        return stringResource(R.string.update_pr_not_found, prNumber)
    }
    return when (state.error) {
        UpdateError.NETWORK -> stringResource(R.string.update_error_network)
        UpdateError.NOT_FOUND -> stringResource(R.string.update_error_not_found)
        UpdateError.NO_APK -> stringResource(R.string.update_error_no_apk)
    }
}
