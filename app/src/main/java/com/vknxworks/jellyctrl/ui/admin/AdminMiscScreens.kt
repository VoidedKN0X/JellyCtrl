package com.vknxworks.jellyctrl.ui.admin

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import com.vknxworks.jellyctrl.data.api.PackageInfo
import com.vknxworks.jellyctrl.data.api.activityLog
import com.vknxworks.jellyctrl.data.api.apiKeys
import com.vknxworks.jellyctrl.data.api.createApiKey
import com.vknxworks.jellyctrl.data.api.deleteDevice
import com.vknxworks.jellyctrl.data.api.devices
import com.vknxworks.jellyctrl.data.api.disablePlugin
import com.vknxworks.jellyctrl.data.api.enablePlugin
import com.vknxworks.jellyctrl.data.api.installPackage
import com.vknxworks.jellyctrl.data.api.itemRaw
import com.vknxworks.jellyctrl.data.api.packages
import com.vknxworks.jellyctrl.data.api.plugins
import com.vknxworks.jellyctrl.data.api.revokeApiKey
import com.vknxworks.jellyctrl.data.api.scheduledTasks
import com.vknxworks.jellyctrl.data.api.serverLog
import com.vknxworks.jellyctrl.data.api.serverLogs
import com.vknxworks.jellyctrl.data.api.startTask
import com.vknxworks.jellyctrl.data.api.stopTask
import com.vknxworks.jellyctrl.data.api.str
import com.vknxworks.jellyctrl.data.api.uninstallPlugin
import com.vknxworks.jellyctrl.data.api.changedOnto
import com.vknxworks.jellyctrl.data.api.config
import com.vknxworks.jellyctrl.data.api.saveConfig
import com.vknxworks.jellyctrl.data.api.saveItem
import com.vknxworks.jellyctrl.data.api.withValues
import com.vknxworks.jellyctrl.ui.components.LoadContent
import com.vknxworks.jellyctrl.ui.components.MessageView
import com.vknxworks.jellyctrl.ui.components.WhileOnScreen
import com.vknxworks.jellyctrl.ui.components.formatBytes
import com.vknxworks.jellyctrl.ui.components.formatDateTime
import com.vknxworks.jellyctrl.ui.components.rememberLoader
import com.vknxworks.jellyctrl.ui.components.rememberPagedLoader
import com.vknxworks.jellyctrl.ui.components.textLines
import com.vknxworks.jellyctrl.ui.nav.AdminCatalogRoute
import com.vknxworks.jellyctrl.ui.nav.AdminLogRoute
import com.vknxworks.jellyctrl.ui.nav.LocalNavigator
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import androidx.compose.ui.res.stringResource
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.str
import kotlin.math.roundToInt
import com.vknxworks.jellyctrl.ui.components.CtrlAlertDialog
import com.vknxworks.jellyctrl.ui.components.CtrlTextField
import com.vknxworks.jellyctrl.ui.components.CtrlListItem
import com.vknxworks.jellyctrl.ui.components.CtrlProgressBar
import com.vknxworks.jellyctrl.ui.components.CtrlSwitch


// ---------- Scheduled tasks ----------

@Composable
fun AdminTasksScreen() {
    val c = LocalContext.current.container
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("admin-tasks") { client.scheduledTasks() }
    // Refreshed while the app is on screen; not in the background.
    WhileOnScreen(loader) { back ->
        if (back) loader.reload(silent = true)
        while (true) { delay(3000); loader.reload(silent = true) }
    }

    AdminScaffold(stringResource(R.string.scheduled_tasks), actions, loader.refreshing, { loader.reload(silent = true) }) {
        LoadContent(loader) { tasks ->
            val grouped = tasks.groupBy { it.category ?: stringResource(R.string.other) }.toSortedMap()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                grouped.forEach { (cat, list) ->
                    item(key = "h-$cat") { SectionTitle(cat) }
                    items(list, key = { it.id }) { t ->
                        val running = t.state == "Running"
                        CtrlListItem(
                            headlineContent = { Text(t.name.orEmpty()) },
                            supportingContent = {
                                Column {
                                    Text(
                                        if (running) t.currentProgressPercentage?.let { stringResource(R.string.running_x_percent, it.roundToInt()) } ?: stringResource(R.string.task_running)
                                        else t.lastExecutionResult?.let { r -> stringResource(R.string.last_run_x_x, formatDateTime(r.endTimeUtc) ?: "?", r.status.orEmpty()) } ?: stringResource(R.string.never_run),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    if (running) {
                                        CtrlProgressBar(
                                            progress = { ((t.currentProgressPercentage ?: 0.0) / 100).toFloat() },
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            drawStopIndicator = {},
                                        )
                                    }
                                }
                            },
                            trailingContent = {
                                IconButton(onClick = {
                                    actions.run(after = { loader.reload(silent = true) }) { if (running) client.stopTask(t.id) else client.startTask(t.id) }
                                }) { Icon(if (running) Icons.Filled.Stop else Icons.Filled.PlayArrow, if (running) stringResource(R.string.stop) else stringResource(R.string.run_now)) }
                            },
                        )
                    }
                }
            }
        }
    }
}

// ---------- Plugins ----------

@Composable
fun AdminPluginsScreen() {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("admin-plugins") { client.plugins() }
    var confirmRemove by remember { mutableStateOf<com.vknxworks.jellyctrl.data.api.PluginInfo?>(null) }

    AdminScaffold(
        stringResource(R.string.plugins), actions, loader.refreshing, { loader.reload(silent = true) },
        floating = { ExtendedFloatingActionButton(shape = com.vknxworks.jellyctrl.ui.theme.CtrlShapes.MainButton, containerColor = com.vknxworks.jellyctrl.ui.theme.CtrlColors.Accent, contentColor = com.vknxworks.jellyctrl.ui.theme.CtrlColors.OnAccent, elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp), onClick = { nav.navigate(AdminCatalogRoute) }, icon = { Icon(Icons.Outlined.Store, stringResource(R.string.get_plugins)) }, text = { Text(stringResource(R.string.get_plugins)) }) },
    ) {
        LoadContent(loader) { plugins ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(plugins, key = { it.id + it.version }) { p ->
                    val active = p.status == "Active"
                    CtrlListItem(
                        headlineContent = { Text("${p.name}  ${p.version}") },
                        supportingContent = {
                            Column {
                                p.description?.takeIf { it.isNotBlank() }?.let { Text(it, maxLines = textLines(2), overflow = TextOverflow.Ellipsis) }
                                if (p.status != "Active" && p.status != "Disabled") {
                                    Text(p.status.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        },
                        trailingContent = {
                            Row {
                                CtrlSwitch(active, onCheckedChange = { on ->
                                    actions.run(if (on) str(R.string.enabled_restart_the_server_to_apply) else str(R.string.disabled_restart_the_server_to_apply), after = { loader.reload(silent = true) }) {
                                        if (on) client.enablePlugin(p) else client.disablePlugin(p)
                                    }
                                })
                                if (p.canUninstall) IconButton(onClick = { confirmRemove = p }) { Icon(Icons.Outlined.Delete, stringResource(R.string.uninstall)) }
                            }
                        },
                    )
                }
            }
        }
    }

    confirmRemove?.let { p ->
        com.vknxworks.jellyctrl.ui.lock.GuardedScreen()
        CtrlAlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text(stringResource(R.string.uninstall_x, p.name.orEmpty())) },
            scrolls = true,
            text = { Text(stringResource(R.string.the_server_needs_a_restart_afterwards)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = null
                    actions.run(str(R.string.uninstalled_restart_the_server_to_finish), after = { loader.reload(silent = true) }) { client.uninstallPlugin(p) }
                }) { Text(stringResource(R.string.uninstall), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun AdminCatalogScreen() {
    val c = LocalContext.current.container
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("admin-catalog") {
        val installed = client.plugins().map { it.id.replace("-", "").lowercase() }.toSet()
        client.packages().sortedBy { it.name.lowercase() } to installed
    }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<PackageInfo?>(null) }

    AdminScaffold(stringResource(R.string.plugin_catalog), actions) {
        LoadContent(loader) { (packages, installed) ->
            Column(Modifier.fillMaxSize()) {
                CtrlTextField(query, { query = it }, label = { Text(stringResource(R.string.search)) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(16.dp))
                val filtered = packages.filter { query.isBlank() || it.name.contains(query, true) || it.category.orEmpty().contains(query, true) }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.guid + it.name }) { p ->
                        val isInstalled = p.guid.replace("-", "").lowercase() in installed
                        CtrlListItem(
                            headlineContent = { Text(p.name) },
                            supportingContent = { Text(listOfNotNull(p.category, p.overview ?: p.description).joinToString(" · "), maxLines = textLines(2), overflow = TextOverflow.Ellipsis) },
                            trailingContent = { if (isInstalled) Text(stringResource(R.string.installed), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.clickable { selected = p },
                        )
                    }
                }
            }
        }
    }

    selected?.let { p ->
        val latest = p.versions.firstOrNull()
        CtrlAlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(p.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.description?.let { Text(it) }
                    Text(stringResource(R.string.plugin_latest_x_for_x, latest?.version ?: "?", latest?.targetAbi ?: "?"), style = MaterialTheme.typography.bodySmall)
                    p.owner?.let { Text(stringResource(R.string.by_x, it), style = MaterialTheme.typography.bodySmall) }
                    latest?.changelog?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text(
                        stringResource(R.string.plugins_run_on_the_server_with),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = latest != null, onClick = {
                    selected = null
                    actions.run(str(R.string.installing_x_restart_the_server_when, p.name)) { client.installPackage(p, latest!!.version) }
                }) { Text(stringResource(R.string.install)) }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}

// ---------- Logs & activity ----------

@Composable
fun AdminLogsScreen() {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val actions = rememberAdminActions()
    val loader = rememberLoader("admin-logs") { c.api.serverLogs().sortedByDescending { it.dateModified } }
    AdminScaffold(stringResource(R.string.logs), actions, loader.refreshing, { loader.reload(silent = true) }) {
        LoadContent(loader) { logs ->
            LazyColumn(Modifier.fillMaxSize()) {
                items(logs, key = { it.name }) { l ->
                    CtrlListItem(
                        headlineContent = { Text(l.name) },
                        supportingContent = { Text("${formatDateTime(l.dateModified).orEmpty()}  ·  ${formatBytes(l.size)}") },
                        modifier = Modifier.clickable { nav.navigate(AdminLogRoute(l.name)) },
                    )
                }
            }
        }
    }
}

@Composable
fun AdminLogScreen(name: String) {
    val context = LocalContext.current
    val c = context.container
    val actions = rememberAdminActions()
    // Server logs can contain access tokens and API keys from request URLs and headers; they're masked here.
    val loader = rememberLoader("admin-log-$name") {
        val text = c.api.serverLog(name)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { text.lines().takeLast(3000).map { JellyfinClient.redact(it) } }
    }
    var filter by remember { mutableStateOf("") }
    AdminScaffold(
        name, actions, loader.refreshing, { loader.reload(silent = true) },
        topActions = {
            IconButton(onClick = {
                val text = loader.value?.joinToString("\n").orEmpty()
                // Logs hold user names, IP addresses and file paths: keep them out of clipboard previews.
                val clip = ClipData.newPlainText(name, text).apply {
                    description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                }
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
            }) { Icon(Icons.Outlined.ContentCopy, stringResource(R.string.copy)) }
        },
    ) {
        LoadContent(loader) { lines ->
            Column(Modifier.fillMaxSize()) {
                CtrlTextField(filter, { filter = it }, label = { Text(stringResource(R.string.filter_e_g_err_wrn_a)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                val shown = if (filter.isBlank()) lines else lines.filter { it.contains(filter, true) }
                val state = rememberLazyListState(initialFirstVisibleItemIndex = (shown.size - 1).coerceAtLeast(0))
                SelectionContainer {
                    LazyColumn(state = state, modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                        items(shown.size) { i ->
                            val line = shown[i]
                            Text(
                                line,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                softWrap = false,
                                color = when {
                                    "[ERR]" in line || "[FTL]" in line -> MaterialTheme.colorScheme.error
                                    "[WRN]" in line -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminActivityScreen() {
    val c = LocalContext.current.container
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberPagedLoader<com.vknxworks.jellyctrl.data.api.ActivityLogEntry>("admin-activity", 100) { start, limit ->
        val r = client.activityLog(start, limit)
        r.items to r.totalRecordCount
    }
    AdminScaffold(stringResource(R.string.activity), actions, false, { loader.refresh() }) {
        if (loader.items.isEmpty() && !loader.loading) {
            MessageView(Icons.Outlined.Info, stringResource(R.string.no_activity_yet))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(loader.items.size) { i ->
                    if (i >= loader.items.size - 10) LaunchedEffect(i) { loader.loadMore() }
                    val a = loader.items[i]
                    CtrlListItem(
                        headlineContent = { Text(a.name.orEmpty()) },
                        supportingContent = {
                            Text(listOfNotNull(a.shortOverview ?: a.overview, formatDateTime(a.date)).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                        },
                        leadingContent = {
                            when (a.severity) {
                                "Error", "Critical" -> Icon(Icons.Outlined.Error, null, tint = MaterialTheme.colorScheme.error)
                                "Warning", "Warn" -> Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.tertiary)
                                else -> Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                    )
                }
            }
        }
    }
}

// ---------- Devices & API keys ----------

@Composable
fun AdminDevicesScreen() {
    val c = LocalContext.current.container
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("admin-devices") { client.devices().sortedByDescending { it.dateLastActivity } }
    var signingOut by remember { mutableStateOf<com.vknxworks.jellyctrl.data.api.DeviceInfo?>(null) }
    AdminScaffold(stringResource(R.string.devices), actions, loader.refreshing, { loader.reload(silent = true) }) {
        LoadContent(loader) { devices ->
            LazyColumn(Modifier.fillMaxSize()) {
                items(devices, key = { it.id ?: it.name.orEmpty() }) { d ->
                    val isThis = d.id == client.deviceId
                    CtrlListItem(
                        headlineContent = { Text((d.customName ?: d.name).orEmpty() + if (isThis) stringResource(R.string.this_app) else "") },
                        supportingContent = {
                            Text(listOfNotNull("${d.appName} ${d.appVersion.orEmpty()}", d.lastUserName, formatDateTime(d.dateLastActivity)).joinToString("  ·  "))
                        },
                        trailingContent = {
                            if (!isThis && d.id != null) {
                                IconButton(onClick = { signingOut = d }) { Icon(Icons.Outlined.Delete, stringResource(R.string.sign_out_device)) }
                            }
                        },
                    )
                }
            }
        }
    }
    signingOut?.let { d ->
        val id = d.id
        com.vknxworks.jellyctrl.ui.lock.GuardedScreen()
        CtrlAlertDialog(
            onDismissRequest = { signingOut = null },
            title = { Text(stringResource(R.string.sign_out_x, (d.customName ?: d.name).orEmpty())) },
            scrolls = true,
            text = { Text(d.lastUserName?.let { stringResource(R.string.device_remove_body_x, it) } ?: stringResource(R.string.device_remove_body)) },
            confirmButton = {
                TextButton(onClick = {
                    signingOut = null
                    if (id != null) actions.run(str(R.string.device_signed_out), after = { loader.reload(silent = true) }) { client.deleteDevice(id) }
                }) { Text(stringResource(R.string.sign_out), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { signingOut = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun AdminKeysScreen() {
    val context = LocalContext.current
    val c = context.container
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("admin-keys") { client.apiKeys() }
    var creating by remember { mutableStateOf(false) }
    var revoking by remember { mutableStateOf<com.vknxworks.jellyctrl.data.api.AuthenticationInfo?>(null) }
    AdminScaffold(
        stringResource(R.string.api_keys), actions, loader.refreshing, { loader.reload(silent = true) },
        floating = { ExtendedFloatingActionButton(shape = com.vknxworks.jellyctrl.ui.theme.CtrlShapes.MainButton, containerColor = com.vknxworks.jellyctrl.ui.theme.CtrlColors.Accent, contentColor = com.vknxworks.jellyctrl.ui.theme.CtrlColors.OnAccent, elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp), onClick = { creating = true }, icon = { Icon(Icons.Outlined.Add, stringResource(R.string.new_key)) }, text = { Text(stringResource(R.string.new_key)) }) },
    ) {
        LoadContent(loader) { keys ->
            if (keys.isEmpty()) {
                MessageView(Icons.Outlined.Info, stringResource(R.string.no_api_keys), stringResource(R.string.keys_let_other_apps_and_scripts))
                return@LoadContent
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(keys, key = { it.accessToken }) { k ->
                    CtrlListItem(
                        headlineContent = { Text(k.appName ?: stringResource(R.string.key)) },
                        supportingContent = { Text("${k.accessToken.take(8)}…  ·  ${formatDateTime(k.dateCreated).orEmpty()}") },
                        trailingContent = {
                            Row {
                                IconButton(onClick = {
                                    // An API key is a password for the whole server: off the clipboard again after a minute.
                                    com.vknxworks.jellyctrl.ui.components.SecretClipboard.copy(context, k.accessToken)
                                }) { Icon(Icons.Outlined.ContentCopy, stringResource(R.string.copy_key)) }
                                IconButton(onClick = { revoking = k }) { Icon(Icons.Outlined.Delete, stringResource(R.string.revoke)) }
                            }
                        },
                    )
                }
            }
        }
    }
    revoking?.let { k ->
        com.vknxworks.jellyctrl.ui.lock.GuardedScreen()
        CtrlAlertDialog(
            onDismissRequest = { revoking = null },
            title = { Text(k.appName?.let { stringResource(R.string.revoke_x, it) } ?: stringResource(R.string.revoke_this_key)) },
            scrolls = true,
            text = { Text(stringResource(R.string.any_app_or_script_using_this)) },
            confirmButton = {
                TextButton(onClick = {
                    revoking = null
                    actions.run(str(R.string.key_revoked), after = { loader.reload(silent = true) }) { client.revokeApiKey(k.accessToken) }
                }) { Text(stringResource(R.string.revoke), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { revoking = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (creating) {
        var app by remember { mutableStateOf("") }
        CtrlAlertDialog(
            onDismissRequest = { creating = false },
            title = { Text(stringResource(R.string.new_api_key)) },
            text = { CtrlTextField(app, { app = it }, label = { Text(stringResource(R.string.app_name_2)) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = app.isNotBlank(), onClick = {
                    creating = false
                    actions.run(str(R.string.key_created), after = { loader.reload(silent = true) }) { client.createApiKey(app.trim()) }
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ---------- Server configuration ----------

/** Edits System/Configuration (section "") or a named section like "encoding" or "network". */
@Composable
fun AdminConfigScreen(section: String, title: String) {
    val c = LocalContext.current.container
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("admin-config-$section") { client.config(section) }
    var edited by remember { mutableStateOf<JsonObject?>(null) }
    val unfinished = remember { mutableStateMapOf<String, Boolean>() }
    var saving by remember { mutableStateOf(false) }

    AdminScaffold(
        title, actions,
        topActions = {
            IconButton(enabled = edited != null && unfinished.isEmpty() && !saving, onClick = {
                val cfg = edited ?: return@IconButton
                val before = loader.value ?: return@IconButton
                saving = true
                actions.run(str(R.string.saved)) {
                    try {
                        val now = client.saveConfig(section, before, cfg)
                        // What was changed while Jellyfin answered stays, on top of what it has now.
                        edited = edited?.takeIf { it != cfg }?.let { changedOnto(cfg, it, now) }
                        loader.set(now)
                    } finally {
                        saving = false
                    }
                }
            }) { Icon(Icons.Outlined.Save, stringResource(R.string.save)) }
        },
    ) {
        LoadContent(loader) { original ->
            val cfg = edited ?: original
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                if (edited != null) {
                    Text(
                        stringResource(R.string.unsaved_changes_tap_save_at_the),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                JsonFieldsEditor(
                    LeftOut.shown(section, cfg),
                    onChange = { k, v -> edited = cfg.with(k, v) },
                    unfinished = unfinished,
                    hidden = LeftOut.KEPT,
                )
            }
        }
    }
}

// ---------- Metadata editor ----------

@Composable
fun EditMetadataScreen(id: String) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("edit-$id") { client.itemRaw(id) }
    var fields by remember { mutableStateOf<Map<String, String>?>(null) }

    AdminScaffold(stringResource(R.string.edit_metadata), actions) {
        LoadContent(loader) { raw ->
            val shown = remember(raw) { MetadataFields.KEYS.associateWith { MetadataFields.shown(raw, it) } }
            val current = fields ?: shown
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MetadataFields.KEYS.forEach { k ->
                    val changed = current[k] != shown[k]
                    CtrlTextField(
                        value = current[k].orEmpty(),
                        onValueChange = { v -> fields = current + (k to v) },
                        label = { Text(humanize(k.removePrefix("Forced")) + if (k in MetadataFields.LISTS) stringResource(R.string.comma_separated) else "") },
                        isError = changed && !MetadataFields.fits(k, current[k].orEmpty()),
                        keyboardOptions = MetadataFields.keyboard(k),
                        singleLine = k != "Overview",
                        minLines = if (k == "Overview") 4 else 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                HorizontalDivider()
                // Only the fields that were changed here: the others may not come back from the text as they were.
                val changes = current.filter { (k, v) -> v != shown[k] }
                Button(enabled = changes.all { (k, v) -> MetadataFields.fits(k, v) }, onClick = {
                    val updated = raw.withValues(changes.mapValues { (k, v) -> MetadataFields.worth(k, v) })
                    actions.run(str(R.string.saved), after = { nav.close(com.vknxworks.jellyctrl.ui.nav.EditMetadataRoute::class) }) { client.saveItem(id, raw, updated) }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save)) }
            }
        }
    }
}

/** The metadata editor's fields as text, and what a text is worth to the server. */
internal object MetadataFields {
    // Jellyfin takes only ForcedSortName; SortName is what it made of it.
    val KEYS = listOf(
        "Name", "OriginalTitle", "ForcedSortName", "Overview", "ProductionYear", "PremiereDate", "OfficialRating",
        "CommunityRating", "CriticRating", "Genres", "Tags", "Studios",
    )
    val LISTS = setOf("Genres", "Tags", "Studios")
    private val RATINGS = setOf("CommunityRating", "CriticRating")
    private val DATE = Regex("\\d{4}-\\d{2}-\\d{2}(T.*)?")

    fun shown(raw: JsonObject, key: String): String = when (val v = raw[key].takeIf { it != JsonNull } ?: if (key == "ForcedSortName") raw["SortName"] else null) {
        is JsonArray -> v.joinToString(", ") { e -> (e as? JsonObject)?.str("Name") ?: (e as? JsonPrimitive)?.content.orEmpty() }
        JsonNull -> ""
        is JsonPrimitive -> v.content
        else -> ""
    }

    /** An emptied field means "not set"; a text that isn't a number or a date yet can't be saved. */
    fun fits(key: String, text: String): Boolean = when (key) {
        "ProductionYear" -> text.isBlank() || text.trim().toIntOrNull() != null
        in RATINGS -> text.isBlank() || (TypedNumbers.mayBeOne(text) && TypedNumbers.one(text) != null)
        "PremiereDate" -> text.isBlank() || DATE.matches(text.trim())
        else -> true
    }

    fun worth(key: String, text: String): Any? = when (key) {
        "Name", "Overview" -> text
        "ProductionYear" -> text.trim().toIntOrNull()
        in RATINGS -> TypedNumbers.one(text)
        "Studios" -> JsonArray(list(text).map { JsonObject(mapOf("Name" to JsonPrimitive(it))) })
        in LISTS -> list(text)
        else -> text.trim().ifEmpty { null }
    }

    fun keyboard(key: String): KeyboardOptions = when (key) {
        "ProductionYear" -> AsTyped.copy(keyboardType = KeyboardType.Number)
        in RATINGS -> AsTyped.copy(keyboardType = KeyboardType.Decimal)
        "Overview" -> KeyboardOptions.Default
        else -> AsTyped
    }

    private fun list(text: String) = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
}
