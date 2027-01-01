package com.vknxworks.jellyctrl.ui.admin
import kotlinx.serialization.json.contentOrNull
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.autofill.ContentDataType

import com.vknxworks.jellyctrl.ui.components.keyboardOnItsSide
import com.vknxworks.jellyctrl.ui.theme.pulseBackground
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.vknxworks.jellyctrl.ui.components.ScreenTopBar
import com.vknxworks.jellyctrl.ui.components.friendlyMessage
import com.vknxworks.jellyctrl.ui.nav.LocalNavigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import androidx.compose.ui.res.stringResource
import com.vknxworks.jellyctrl.R
import androidx.compose.ui.res.pluralStringResource
import com.vknxworks.jellyctrl.ui.components.CtrlTextField
import com.vknxworks.jellyctrl.ui.components.CtrlListItem
import com.vknxworks.jellyctrl.ui.components.CtrlSwitch


/** Runs admin actions and reports success/failure in a snackbar. */
class AdminActions(private val scope: CoroutineScope, val snackbar: SnackbarHostState) {
    fun run(success: String? = null, after: () -> Unit = {}, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                after()
                if (success != null) say(success)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                say(e.friendlyMessage())
            }
        }
    }

    private var last: Job? = null

    /** On its own, in place of an earlier message, also of one still waiting: a change mustn't wait for the last one's message to go away. */
    private fun say(text: String) {
        last?.cancel()
        last = scope.launch { snackbar.showSnackbar(text) }
    }
}

@Composable
fun rememberAdminActions(): AdminActions {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    return remember { AdminActions(scope, snackbar) }
}

@Composable
fun AdminScaffold(
    title: String,
    actions: AdminActions,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    topActions: @Composable RowScope.() -> Unit = {},
    floating: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val nav = LocalNavigator.current
    Scaffold(
        modifier = Modifier.pulseBackground(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            if (keyboardOnItsSide()) Spacer(Modifier.statusBarsPadding()) else ScreenTopBar(title, actions = topActions)
        },
        containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(actions.snackbar, Modifier.imePadding()) },
        floatingActionButton = floating,
    ) { padding ->
        if (onRefresh != null) {
            PullToRefreshBox(refreshing, onRefresh, Modifier.padding(padding).fillMaxSize()) { content() }
        } else {
            androidx.compose.foundation.layout.Box(Modifier.padding(padding).fillMaxSize()) { content() }
        }
    }
}

/** "EnableRemoteAccess" -> "Enable remote access" */
fun humanize(key: String): String {
    val spaced = key.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2").replace(Regex("([A-Z]+)([A-Z][a-z])"), "$1 $2")
    return spaced.split(' ').mapIndexed { i, w ->
        ACRONYMS[w.lowercase()] ?: if (i == 0) w.lowercase().replaceFirstChar { it.uppercase() } else w.lowercase()
    }.joinToString(" ")
}

private val ACRONYMS = mapOf(
    "tv" to "TV", "hls" to "HLS", "url" to "URL", "urls" to "URLs", "api" to "API", "dlna" to "DLNA", "upnp" to "UPnP",
    "https" to "HTTPS", "http" to "HTTP", "ssl" to "SSL", "ffmpeg" to "FFmpeg", "vaapi" to "VA-API", "qsv" to "QSV",
    "nvenc" to "NVENC", "hevc" to "HEVC", "av1" to "AV1", "ip" to "IP", "ipv4" to "IPv4", "ipv6" to "IPv6", "lan" to "LAN",
    "id" to "ID", "ids" to "IDs", "uri" to "URI", "cpu" to "CPU", "gpu" to "GPU", "hdr" to "HDR", "vpp" to "VPP", "h264" to "H.264",
    "h265" to "H.265", "vp9" to "VP9", "mpeg2" to "MPEG-2", "vc1" to "VC-1", "nfo" to "NFO", "ui" to "UI", "css" to "CSS",
)

/**
 * Edits the simple fields (booleans, numbers, text, string lists) of a JSON settings object.
 * Nested objects are kept untouched so saving never drops settings this app doesn't understand.
 * [unfinished] holds the numbers that are missing; while there are any, the page mustn't save.
 * [names] gives a field's name in the user's language; without one it's put together from the server's own word.
 */
@Composable
fun ColumnScope.JsonFieldsEditor(obj: JsonObject, onChange: (String, JsonElement) -> Unit, unfinished: MutableMap<String, Boolean>, hidden: Set<String> = emptySet(), names: Map<String, Int> = emptyMap()) {
    @Composable fun nameOf(key: String) = names[key]?.let { stringResource(it) } ?: humanize(key)
    obj.entries.filter { it.key !in hidden }.sortedBy { (k, v) -> (if (v is JsonPrimitive && v.booleanOrNull != null) "0" else "1") + k }.forEach { (key, value) ->
        when {
            value is JsonPrimitive && value.booleanOrNull != null && !value.isString -> {
                val checked = value.booleanOrNull == true
                CtrlListItem(
                    headlineContent = { Text(nameOf(key)) },
                    trailingContent = { CtrlSwitch(checked, onCheckedChange = { onChange(key, JsonPrimitive(it)) }) },
                    modifier = Modifier.clickable { onChange(key, JsonPrimitive(!checked)) },
                )
            }
            key !in OPTIONAL_NUMBERS && value is JsonPrimitive && !value.isString && (value.longOrNull != null || value.doubleOrNull != null) -> {
                TypedField(
                    value = value.content,
                    worth = TypedNumbers::one,
                    taken = TypedNumbers::mayBeOne,
                    onMissing = { if (it) unfinished[key] = true else unfinished.remove(key) },
                    onChange = { onChange(key, it) },
                    label = nameOf(key),
                    keyboard = KeyboardType.Number,
                )
            }
            key in OPTIONAL_NUMBERS && value is JsonPrimitive && (value is JsonNull || !value.isString) -> {
                TypedField(
                    value = value.contentOrNull.orEmpty(),
                    worth = TypedNumbers::optional,
                    taken = { true },
                    onMissing = { if (it) unfinished[key] = true else unfinished.remove(key) },
                    onChange = { onChange(key, it) },
                    label = nameOf(key),
                    keyboard = KeyboardType.Number,
                )
            }
            // "Not set" and a text are one field: it mustn't become another one at the first letter.
            value is JsonPrimitive && (value is JsonNull || value.isString) && isSecretKey(key) ->
                SecretField(key, value.contentOrNull.orEmpty()) { onChange(key, JsonPrimitive(it)) }
            value is JsonPrimitive && (value is JsonNull && key in OPTIONAL_TEXTS || value.isString) -> {
                val text = value.contentOrNull.orEmpty()
                val wasNull = remember { value is JsonNull }
                CtrlTextField(
                    value = text,
                    onValueChange = { onChange(key, if (it.isEmpty() && wasNull) JsonNull else JsonPrimitive(it)) },
                    label = { Text(nameOf(key)) },
                    placeholder = if (value is JsonNull) { { Text(stringResource(R.string.not_set)) } } else null,
                    singleLine = text.length < 80,
                    keyboardOptions = AsTyped,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            // Of a setting this app doesn't know, nothing says whether it is a text or a number.
            value is JsonNull ->
                CtrlTextField(
                    value = stringResource(R.string.not_set),
                    onValueChange = {},
                    label = { Text(nameOf(key)) },
                    enabled = false,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            value is JsonArray && value.all { it is JsonPrimitive && it.isString } -> {
                TypedField(
                    value = value.joinToString(", ") { (it as JsonPrimitive).content },
                    worth = { t -> JsonArray(TypedNumbers.words(t).map { JsonPrimitive(it) }) },
                    taken = { true },
                    onChange = { onChange(key, it) },
                    label = stringResource(R.string.x_comma_separated, nameOf(key)),
                )
            }
            else -> Unit
        }
    }
    val skipped = obj.entries.count { (k, v) -> k !in hidden && (v is JsonObject || (v is JsonArray && !v.all { it is JsonPrimitive && it.isString })) }
    if (skipped > 0) {
        Text(
            pluralStringResource(R.plurals.skipped_advanced_settings, skipped, skipped),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

/**
 * A field whose value isn't its text. The text stands as it was typed ("1, " too) until the value changes from elsewhere.
 * One that is worth nothing, such as an emptied port, is marked and changes nothing.
 */
@Composable
private fun <T : JsonElement> TypedField(
    value: String, worth: (String) -> T?, taken: (String) -> Boolean, onChange: (T) -> Unit,
    label: String, keyboard: KeyboardType = KeyboardType.Text, onMissing: (Boolean) -> Unit = {},
) {
    var typed by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(worth(value)) }
    if (sent != worth(value)) { typed = null; sent = worth(value) } // changed from elsewhere
    val text = typed ?: value
    val missing = worth(text) == null
    LaunchedEffect(missing) { onMissing(missing) }
    CtrlTextField(
        value = text,
        onValueChange = { t ->
            if (taken(t)) {
                typed = t
                worth(t)?.let { sent = it; onChange(it) }
            }
        },
        label = { Text(label) },
        isError = missing,
        singleLine = keyboard == KeyboardType.Number,
        keyboardOptions = AsTyped.copy(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/** Addresses, paths, codes and user names: the keyboard mustn't turn them into words it knows. */
internal val AsTyped = KeyboardOptions(autoCorrectEnabled = false)

/** Whole numbers that may be left empty, which means no limit, or that Jellyfin decides. Without a value they look like a text. */
private val OPTIONAL_NUMBERS = setOf("MaxParentalRating", "MaxParentalSubRating", "ActivityLogRetentionDays", "GuideDays")

/** Texts Jellyfin may have no value for. */
private val OPTIONAL_TEXTS = setOf(
    "MetadataPath", "PreferredMetadataLanguage", "MetadataCountryCode", "ServerName", "UICulture", "CachePath",
    "TranscodingTempPath", "FallbackFontPath", "VaapiDevice", "QsvDevice",
    "EncoderPreset", "HardwareAccelerationType", "OpenclDevice",
    "BaseUrl", "CertificatePath",
    "RecordingPath", "MovieRecordingPath", "SeriesRecordingPath", "RecordingPostProcessor", "RecordingPostProcessorArguments",
    "LoginDisclaimer", "CustomCss",
)

/** Settings that Jellyfin leaves out of its answer while they have no value, by page. Shown as "not set", and sent only once something was typed. */
internal object LeftOut {
    private val KEYS = mapOf(
        "" to listOf("ActivityLogRetentionDays", "CachePath"),
        "encoding" to listOf("TranscodingTempPath", "FallbackFontPath"),
        "livetv" to listOf("GuideDays", "RecordingPath", "MovieRecordingPath", "SeriesRecordingPath", "RecordingPostProcessor"),
        "branding" to listOf("LoginDisclaimer", "CustomCss"),
    )

    /** Jellyfin keeps these itself: it refuses everything when the first one changes, and the others only tell something. */
    val KEPT = setOf("EncoderAppPath", "EncoderAppPathDisplay", "SplashscreenLocation")

    fun shown(section: String, config: JsonObject): JsonObject =
        if (config.isEmpty()) config else JsonObject(KEYS[section].orEmpty().associateWith { JsonNull } + config)
}

/** What a text field's words are worth, read at every key. */
internal object TypedNumbers {
    private val ONE = Regex("\\s*-?\\d*([.,]\\d*)?\\s*")

    fun mayBeOne(text: String): Boolean = ONE.matches(text)

    fun one(text: String): JsonPrimitive? {
        val t = text.trim().replace(',', '.')
        return t.toLongOrNull()?.let { JsonPrimitive(it) } ?: t.toDoubleOrNull()?.let { JsonPrimitive(it) }
    }

    /** A whole number or nothing; 0 is a number. What is neither is worth nothing and keeps the page from saving. */
    fun optional(text: String): JsonPrimitive? = if (text.isBlank()) JsonNull else text.trim().toIntOrNull()?.let { JsonPrimitive(it) }

    fun words(text: String): List<String> = text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
}

private val SECRET_KEY_RE = Regex("(?i)(password|passwd|secret|token|api_?key|private_?key|passphrase)")

/** Settings whose value is a credential (e.g. CertificatePassword) are masked until the user chooses to show them. */
fun isSecretKey(key: String): Boolean = SECRET_KEY_RE.containsMatchIn(key)

@Composable
private fun SecretField(key: String, value: String, onChange: (String) -> Unit) {
    var shown by rememberSaveable(key) { mutableStateOf(false) }
    CtrlTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(humanize(key)) },
        placeholder = { Text(stringResource(R.string.not_set)) },
        singleLine = true,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            IconButton(onClick = { shown = !shown }) {
                Icon(if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (shown) stringResource(R.string.hide) else stringResource(R.string.show))
            }
        },
        // A server setting, not a login: other apps' autofill services shouldn't offer to save it.
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).semantics { contentDataType = ContentDataType.None },
    )
}

fun JsonObject.with(key: String, value: JsonElement): JsonObject = JsonObject(toMutableMap().apply { put(key, value) })

@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = com.vknxworks.jellyctrl.ui.theme.CtrlType.Label,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}
