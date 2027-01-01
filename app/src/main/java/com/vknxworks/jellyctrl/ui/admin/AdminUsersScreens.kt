package com.vknxworks.jellyctrl.ui.admin
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.autofill.ContentDataType

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.data.api.isAtLeast
import com.vknxworks.jellyctrl.data.api.adminSetPassword
import com.vknxworks.jellyctrl.data.api.allUsers
import com.vknxworks.jellyctrl.data.api.createUser
import com.vknxworks.jellyctrl.data.api.deleteUser
import com.vknxworks.jellyctrl.data.api.str
import com.vknxworks.jellyctrl.data.api.changedOnto
import com.vknxworks.jellyctrl.data.api.policy
import com.vknxworks.jellyctrl.data.api.saveUser
import com.vknxworks.jellyctrl.data.api.userRaw
import com.vknxworks.jellyctrl.data.api.virtualFolders
import com.vknxworks.jellyctrl.ui.components.ArtImage
import com.vknxworks.jellyctrl.ui.components.LoadContent
import com.vknxworks.jellyctrl.ui.components.formatDateTime
import com.vknxworks.jellyctrl.ui.components.rememberLoader
import com.vknxworks.jellyctrl.ui.nav.AdminUserRoute
import com.vknxworks.jellyctrl.ui.nav.LocalNavigator
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import androidx.compose.ui.res.stringResource
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.str
import com.vknxworks.jellyctrl.ui.components.CtrlAlertDialog
import com.vknxworks.jellyctrl.ui.components.CtrlTextField
import com.vknxworks.jellyctrl.ui.components.CtrlListItem


/** Password keyboards don't learn or suggest what's typed. */
// Another user's password, not yours: other apps' autofill services shouldn't offer to save it.
private val NoAutofill = Modifier.semantics { contentDataType = ContentDataType.None }

private val PasswordKeyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)

@Composable
fun AdminUsersScreen() {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("admin-users") { client.allUsers() }
    var creating by remember { mutableStateOf(false) }

    AdminScaffold(
        stringResource(R.string.users), actions, loader.refreshing, { loader.reload(silent = true) },
        floating = { ExtendedFloatingActionButton(shape = com.vknxworks.jellyctrl.ui.theme.CtrlShapes.MainButton, containerColor = com.vknxworks.jellyctrl.ui.theme.CtrlColors.Accent, contentColor = com.vknxworks.jellyctrl.ui.theme.CtrlColors.OnAccent, elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp), onClick = { creating = true }, icon = { Icon(Icons.Outlined.Add, stringResource(R.string.add_user)) }, text = { Text(stringResource(R.string.add_user)) }) },
    ) {
        LoadContent(loader) { users ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(users, key = { it.id }) { u ->
                    CtrlListItem(
                        headlineContent = { Text(u.name.orEmpty()) },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    if (u.policy?.isAdministrator == true) stringResource(R.string.administrator) else null,
                                    if (u.policy?.isDisabled == true) stringResource(R.string.disabled) else null,
                                    if (u.policy?.isHidden == true) stringResource(R.string.hidden) else null,
                                    u.lastActivityDate?.let { stringResource(R.string.active_x, formatDateTime(it).orEmpty()) },
                                ).joinToString("  ·  ").ifBlank { stringResource(R.string.never_signed_in) }
                            )
                        },
                        leadingContent = {
                            Box(Modifier.size(40.dp).clip(com.vknxworks.jellyctrl.ui.theme.CtrlShapes.Control)) {
                                if (u.primaryImageTag != null) ArtImage(client.userImageUrl(u.id, u.primaryImageTag), Modifier.fillMaxSize())
                                else Icon(
                                    when {
                                        u.policy?.isDisabled == true -> Icons.Outlined.Block
                                        u.policy?.isAdministrator == true -> Icons.Outlined.AdminPanelSettings
                                        else -> Icons.Outlined.Person
                                    },
                                    null,
                                    Modifier.align(Alignment.Center),
                                )
                            }
                        },
                        modifier = Modifier.clickable { nav.navigate(AdminUserRoute(u.id)) },
                    )
                }
            }
        }
    }

    if (creating) {
        var name by remember { mutableStateOf("") }
        var pw by remember { mutableStateOf("") }
        CtrlAlertDialog(
            onDismissRequest = { creating = false },
            title = { Text(stringResource(R.string.new_user)) },
            scrolls = true,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CtrlTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, keyboardOptions = AsTyped)
                    CtrlTextField(pw, { pw = it }, label = { Text(stringResource(R.string.password_optional)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = PasswordKeyboard, modifier = NoAutofill)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    creating = false
                    actions.run(str(R.string.user_created), after = { loader.reload(silent = true) }) { client.createUser(name.trim(), pw) }
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun AdminUserScreen(id: String) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val actions = rememberAdminActions()
    val client = c.api
    val loader = rememberLoader("admin-user-$id") {
        coroutineScope {
            // Without the rights there is nothing to show here: an empty page would be saved as "no rights".
            val user = async { client.userRaw(id).also { it.policy() } }
            val libs = async { runCatching { client.virtualFolders() }.getOrDefault(emptyList()) }
            user.await() to libs.await()
        }
    }
    // What the rights and the name were when the changes began; only the difference is saved.
    var policyBefore by remember { mutableStateOf<JsonObject?>(null) }
    var nameBefore by remember { mutableStateOf<String?>(null) }
    var policy by remember { mutableStateOf<JsonObject?>(null) }
    var name by remember { mutableStateOf<String?>(null) }
    val unfinished = remember { mutableStateMapOf<String, Boolean>() }
    var saving by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf<String?>(null) }

    AdminScaffold(name ?: stringResource(R.string.user), actions) {
        LoadContent(loader) { (user, libs) ->
            val before = policyBefore ?: user.policy().also { policyBefore = it }
            val p = policy ?: before
            val wasName = nameBefore ?: user.str("Name").orEmpty().also { nameBefore = it }
            val currentName = name ?: wasName.also { name = it }
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SectionTitle(stringResource(R.string.profile))
                CtrlTextField(
                    currentName, { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true, keyboardOptions = AsTyped,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                // Under each other when a large text leaves no room for both.
                FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = unfinished.isEmpty() && !saving, onClick = {
                        saving = true
                        actions.run(str(R.string.saved)) {
                            try {
                                val saved = client.saveUser(id, currentName.takeIf { it != wasName }, before, p)
                                // What was changed while Jellyfin answered stays, on top of what it has now.
                                policy = policy?.let { changedOnto(p, it, saved) }
                                policyBefore = saved
                                nameBefore = currentName
                            } finally {
                                saving = false
                            }
                        }
                    }) { Text(stringResource(R.string.save_changes)) }
                    OutlinedButton(onClick = { newPassword = "" }) { Text(stringResource(R.string.set_password)) }
                }

                SectionTitle(stringResource(R.string.library_access))
                val allFolders = p["EnableAllFolders"]?.jsonPrimitive?.booleanOrNull ?: true
                CtrlListItem(
                    headlineContent = { Text(stringResource(R.string.access_to_all_libraries)) },
                    // The whole row ticks it; TalkBack reads the text with the box.
                    modifier = Modifier.toggleable(allFolders, role = Role.Checkbox) { policy = p.with("EnableAllFolders", JsonPrimitive(it)) },
                    trailingContent = { Checkbox(allFolders, onCheckedChange = null) },
                )
                if (!allFolders) {
                    val enabled = (p["EnabledFolders"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty().toSet()
                    libs.forEach { lib ->
                        val libId = lib.itemId ?: return@forEach
                        val on = libId in enabled
                        CtrlListItem(
                            headlineContent = { Text(lib.name.orEmpty()) },
                            modifier = Modifier.toggleable(on, role = Role.Checkbox) { checked ->
                                val next = if (checked) enabled + libId else enabled - libId
                                policy = p.with("EnabledFolders", JsonArray(next.map { JsonPrimitive(it) }))
                            },
                            leadingContent = { Checkbox(on, onCheckedChange = null) },
                        )
                    }
                }

                SectionTitle(stringResource(R.string.permissions))
                // Jellyfin leaves these out when there is no limit. Servers before 10.11 don't know the second.
                val limits = listOfNotNull("MaxParentalRating", "MaxParentalSubRating".takeIf { isAtLeast(client.serverVersion, 10, 11) })
                JsonFieldsEditor(
                    JsonObject(limits.associateWith { JsonNull } + p),
                    onChange = { k, v -> policy = p.with(k, v) },
                    unfinished = unfinished,
                    hidden = setOf(
                        "EnableAllFolders", "EnabledFolders", "AuthenticationProviderId", "PasswordResetProviderId",
                        "BlockedTags", "AllowedTags", "BlockUnratedItems", "AccessSchedules", "EnabledChannels", "EnabledDevices",
                        "BlockedMediaFolders", "BlockedChannels", "EnableContentDeletionFromFolders", "SyncPlayAccess",
                    ),
                    names = PolicyNames,
                )

                HorizontalDivider(Modifier.padding(vertical = 16.dp))
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.delete_user), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    newPassword?.let { pw ->
        CtrlAlertDialog(
            onDismissRequest = { newPassword = null },
            title = { Text(stringResource(R.string.set_password)) },
            scrolls = true,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CtrlTextField(pw, { newPassword = it }, label = { Text(stringResource(R.string.new_password_blank_removes_it)) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = PasswordKeyboard, modifier = NoAutofill)
                    if (pw.isEmpty()) {
                        Text(
                            name?.let { stringResource(R.string.no_password_warning_x, it) } ?: stringResource(R.string.no_password_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    newPassword = null
                    actions.run(if (pw.isEmpty()) str(R.string.password_removed) else str(R.string.password_updated)) { client.adminSetPassword(id, pw) }
                }) {
                    if (pw.isEmpty()) Text(stringResource(R.string.remove_password), color = MaterialTheme.colorScheme.error) else Text(stringResource(R.string.save))
                }
            },
            dismissButton = { TextButton(onClick = { newPassword = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (confirmDelete) {
        com.vknxworks.jellyctrl.ui.lock.GuardedScreen()
        CtrlAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(name?.let { stringResource(R.string.delete_x_q, it) } ?: stringResource(R.string.delete_user_q)) },
            scrolls = true,
            text = { Text(stringResource(R.string.their_watch_history_favorites_and_settings)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    actions.run(after = { nav.close(com.vknxworks.jellyctrl.ui.nav.AdminUserRoute::class) }) { client.deleteUser(id) }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** What the server calls each permission, in the user's language. */
private val PolicyNames = mapOf(
    "IsAdministrator" to R.string.policy_is_administrator,
    "IsDisabled" to R.string.policy_is_disabled,
    "IsHidden" to R.string.policy_is_hidden,
    "EnableCollectionManagement" to R.string.policy_enable_collection_management,
    "EnableSubtitleManagement" to R.string.policy_enable_subtitle_management,
    "EnableLyricManagement" to R.string.policy_enable_lyric_management,
    "EnableUserPreferenceAccess" to R.string.policy_enable_user_preference_access,
    "EnableRemoteControlOfOtherUsers" to R.string.policy_enable_remote_control_of_other_users,
    "EnableSharedDeviceControl" to R.string.policy_enable_shared_device_control,
    "EnableRemoteAccess" to R.string.policy_enable_remote_access,
    "EnableLiveTvAccess" to R.string.policy_enable_live_tv_access,
    "EnableLiveTvManagement" to R.string.policy_enable_live_tv_management,
    "EnableMediaPlayback" to R.string.policy_enable_media_playback,
    "EnableAudioPlaybackTranscoding" to R.string.policy_enable_audio_playback_transcoding,
    "EnableVideoPlaybackTranscoding" to R.string.policy_enable_video_playback_transcoding,
    "EnablePlaybackRemuxing" to R.string.policy_enable_playback_remuxing,
    "ForceRemoteSourceTranscoding" to R.string.policy_force_remote_source_transcoding,
    "EnableContentDeletion" to R.string.policy_enable_content_deletion,
    "EnableContentDownloading" to R.string.policy_enable_content_downloading,
    "EnableSyncTranscoding" to R.string.policy_enable_sync_transcoding,
    "EnableMediaConversion" to R.string.policy_enable_media_conversion,
    "EnableAllDevices" to R.string.policy_enable_all_devices,
    "EnableAllChannels" to R.string.policy_enable_all_channels,
    "EnablePublicSharing" to R.string.policy_enable_public_sharing,
    "MaxParentalRating" to R.string.policy_max_parental_rating,
    "MaxParentalSubRating" to R.string.policy_max_parental_sub_rating,
    "InvalidLoginAttemptCount" to R.string.policy_invalid_login_attempt_count,
    "LoginAttemptsBeforeLockout" to R.string.policy_login_attempts_before_lockout,
    "MaxActiveSessions" to R.string.policy_max_active_sessions,
    "RemoteClientBitrateLimit" to R.string.policy_remote_client_bitrate_limit,
)
