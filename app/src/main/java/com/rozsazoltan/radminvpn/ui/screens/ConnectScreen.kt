package com.rozsazoltan.radminvpn.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rozsazoltan.radminvpn.R
import com.rozsazoltan.radminvpn.model.ActivityEvent
import com.rozsazoltan.radminvpn.model.MemberRole
import com.rozsazoltan.radminvpn.model.NetworkInfo
import com.rozsazoltan.radminvpn.model.NetworkMember
import com.rozsazoltan.radminvpn.ui.AppViewModel
import com.rozsazoltan.radminvpn.ui.components.ConnectionCard
import com.rozsazoltan.radminvpn.ui.theme.Mint
import com.rozsazoltan.radminvpn.ui.theme.Muted
import com.rozsazoltan.radminvpn.ui.theme.Red
import com.rozsazoltan.radminvpn.ui.theme.Surface
import com.rozsazoltan.radminvpn.util.validateNetworkName
import com.rozsazoltan.radminvpn.util.validateNetworkPassword

@Composable
fun ConnectScreen(vm: AppViewModel, onConnect: () -> Unit, onSettings: () -> Unit) {
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val activity by vm.activity.collectAsStateWithLifecycle()
    val pinnedNetworks by vm.pinnedNetworks.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf<NetworkInfo?>(null) }
    var showJoin by remember { mutableStateOf(false) }
    var showActivity by remember { mutableStateOf(false) }
    var logNetwork by remember { mutableStateOf<NetworkInfo?>(null) }
    val hasNetworks = snapshot.networks.isNotEmpty()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = if (hasNetworks && !showJoin) 96.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        IconButton(onClick = { showActivity = true }) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = stringResource(R.string.recent_activity),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_logo),
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                    )
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        IconButton(onClick = onSettings) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }
            item {
                ConnectionCard(
                    status = status,
                    snapshot = snapshot,
                    onConnect = onConnect,
                    onDisconnect = { vm.disconnect() },
                    onRetryInterface = { vm.retryInterface() },
                )
            }
            item {
                NetworksCard(
                    networks = snapshot.networks,
                    pinnedNetworks = pinnedNetworks,
                    onLeave = { confirmLeave = it },
                    onTogglePin = { vm.togglePin(it) },
                    onViewLog = { logNetwork = it },
                    onPing = vm.repo::ping,
                )
            }
            if (!hasNetworks || showJoin) {
                item {
                    JoinNetworkCard(
                        enabled = status.connected,
                        onJoin = vm::join,
                        onCancel = if (hasNetworks) ({ showJoin = false }) else null,
                        onDone = { showJoin = false },
                    )
                }
            }
        }
        if (hasNetworks && !showJoin) {
            SmallFloatingActionButton(
                onClick = { showJoin = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_network))
            }
        }
    }

    if (showActivity) {
        ActivityDialog(
            events = activity,
            title = stringResource(R.string.recent_activity),
            emptyText = stringResource(R.string.no_recent_activity),
            onDismiss = { showActivity = false },
        )
    }

    logNetwork?.let { net ->
        ActivityDialog(
            events = activity.filter { net.networkId in it.networkIds },
            title = stringResource(R.string.network_activity_title, net.name),
            emptyText = stringResource(R.string.no_network_activity),
            onDismiss = { logNetwork = null },
        )
    }

    confirmLeave?.let { net ->
        AlertDialog(
            onDismissRequest = { confirmLeave = null },
            title = { Text(stringResource(R.string.confirm_leave_title, net.name)) },
            text = { Text(stringResource(R.string.confirm_leave_desc)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.leaveNetwork(net.networkId)
                    confirmLeave = null
                }) { Text(stringResource(R.string.leave_network)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun NetworksCard(
    networks: List<NetworkInfo>,
    pinnedNetworks: Set<String>,
    onLeave: (NetworkInfo) -> Unit,
    onTogglePin: (String) -> Unit,
    onViewLog: (NetworkInfo) -> Unit,
    onPing: suspend (Long) -> Double?,
) {
    Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.your_networks), style = MaterialTheme.typography.titleSmall)
            if (networks.isEmpty()) {
                Text(stringResource(R.string.no_networks_yet), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.no_networks_hint), style = MaterialTheme.typography.bodySmall, color = Muted)
            } else {
                networks.sortedWith(
                    compareBy<NetworkInfo> { it.networkId !in pinnedNetworks }.thenBy { it.name.lowercase() },
                ).forEach { net ->
                    val pinned = net.networkId in pinnedNetworks
                    var expanded by rememberSaveable(net.networkId) { mutableStateOf(false) }
                    var menuOpen by remember(net.networkId) { mutableStateOf(false) }
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) network@{
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).heightIn(min = 48.dp).toggleable(expanded) { expanded = it },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                                Column(Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (pinned) {
                                            Icon(
                                                Icons.Filled.PushPin,
                                                contentDescription = null,
                                                tint = Muted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Text(net.name, style = MaterialTheme.typography.bodyLarge)
                                    }
                                    Text(
                                        stringResource(roleLabel(net.ownRole)) + " · " +
                                            pluralStringResource(R.plurals.members_count, net.memberCount, net.memberCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (net.pendingApproval) Red else Muted,
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.network_actions))
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(if (pinned) R.string.unpin_network else R.string.pin_network))
                                        },
                                        onClick = { menuOpen = false; onTogglePin(net.networkId) },
                                        leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.view_log)) },
                                        onClick = { menuOpen = false; onViewLog(net) },
                                        leadingIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.leave_network)) },
                                        onClick = { menuOpen = false; onLeave(net) },
                                    )
                                }
                            }
                        }
                        if (!expanded) return@network
                        Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (net.members.isEmpty()) {
                                Text(
                                    stringResource(R.string.no_members_visible),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Muted,
                                )
                            } else {
                                net.members.forEach { member ->
                                    var selected by remember(net.networkId, member.rid) { mutableStateOf(false) }
                                    if (selected) {
                                        MemberDialog(member, onPing) { selected = false }
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { selected = true },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(member.name, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                member.vip + " · " + stringResource(roleLabel(member.role)),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Muted,
                                            )
                                        }
                                        Text(
                                            stringResource(
                                                if (member.online) R.string.member_online else R.string.member_offline,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (member.online) Mint else Muted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberDialog(member: NetworkMember, onPing: suspend (Long) -> Double?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(member.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.vpn_address_label, member.vip))
                Text(stringResource(roleLabel(member.role)))
                Text(stringResource(if (member.online) R.string.member_online else R.string.member_offline))
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(member.name, member.vip))
                    onClose()
                }) { Text(stringResource(R.string.copy_ip)) }
                TextButton(enabled = member.online && !pending, onClick = {
                    pending = true
                    result = null
                    scope.launch {
                        val millis = withTimeoutOrNull(10_000) { onPing(member.rid) }
                        result = if (millis == null) context.getString(R.string.ping_failed)
                            else context.getString(R.string.ping_result, millis)
                        pending = false
                    }
                }) { Text(stringResource(R.string.member_ping)) }
                TextButton(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("smb://${member.vip}/"))
                    try {
                        context.startActivity(intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        result = context.getString(R.string.smb_unavailable)
                    } catch (_: SecurityException) {
                        result = context.getString(R.string.smb_unavailable)
                    }
                }) { Text(stringResource(R.string.shared_folders)) }
                result?.let { Text(it) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

private fun roleLabel(role: MemberRole): Int = when (role) {
    MemberRole.ADMIN -> R.string.role_owner
    MemberRole.PENDING -> R.string.role_pending
    MemberRole.MEMBER, MemberRole.UNKNOWN -> R.string.role_member
}

@Composable
private fun JoinNetworkCard(
    enabled: Boolean,
    onJoin: (String, CharArray?) -> Unit,
    onCancel: (() -> Unit)?,
    onDone: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }

    Card(colors = CardDefaults.cardColors(containerColor = Surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.join_network_title), style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text(stringResource(R.string.network_name)) },
                singleLine = true,
                isError = error == R.string.name_invalid,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = null },
                label = { Text(stringResource(R.string.password)) },
                singleLine = true,
                isError = error == R.string.password_invalid,
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.password_optional_hint), style = MaterialTheme.typography.bodySmall, color = Muted)
            if (!enabled) {
                Text(stringResource(R.string.connect_to_join), style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            error?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = Red) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { reveal = !reveal }) { Text(stringResource(R.string.show_password)) }
                Button(
                    enabled = enabled,
                    onClick = {
                        error = when {
                            !validateNetworkName(name) -> R.string.name_invalid
                            password.isNotEmpty() && !validateNetworkPassword(password) -> R.string.password_invalid
                            else -> null
                        }
                        if (error == null) {
                            onJoin(name.trim(), password.takeIf { it.isNotEmpty() }?.toCharArray())
                            name = ""
                            password = ""
                            reveal = false
                            onDone()
                        }
                    },
                ) { Text(stringResource(R.string.start_join)) }
                if (onCancel != null) {
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}

@Composable
private fun ActivityDialog(
    events: List<ActivityEvent>,
    title: String,
    emptyText: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (events.isEmpty()) {
                    Text(emptyText, style = MaterialTheme.typography.bodySmall, color = Muted)
                } else {
                    events.forEach { event ->
                        Text(
                            event.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (event.isError) Red else Muted,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}
