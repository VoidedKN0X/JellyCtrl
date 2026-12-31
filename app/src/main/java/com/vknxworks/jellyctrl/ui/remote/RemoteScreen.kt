package com.vknxworks.jellyctrl.ui.remote

import com.vknxworks.jellyctrl.ui.components.textLines
import com.vknxworks.jellyctrl.ui.theme.pulseBackground
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import com.vknxworks.jellyctrl.data.api.SessionInfo
import com.vknxworks.jellyctrl.data.api.sessionMessage
import com.vknxworks.jellyctrl.data.api.sessionPlaystate
import com.vknxworks.jellyctrl.data.api.sessions
import com.vknxworks.jellyctrl.data.api.ticksToMs
import com.vknxworks.jellyctrl.ui.components.ArtImage
import com.vknxworks.jellyctrl.ui.components.LoadContent
import com.vknxworks.jellyctrl.ui.components.MessageView
import com.vknxworks.jellyctrl.ui.components.ScreenTopBar
import com.vknxworks.jellyctrl.ui.components.WhileOnScreen
import com.vknxworks.jellyctrl.ui.components.formatClock
import com.vknxworks.jellyctrl.ui.components.friendlyMessage
import com.vknxworks.jellyctrl.ui.components.landscapeImage
import com.vknxworks.jellyctrl.ui.components.rememberLoader
import com.vknxworks.jellyctrl.ui.nav.LocalNavigator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.ui.components.CtrlAlertDialog
import com.vknxworks.jellyctrl.ui.components.CtrlTextField
import com.vknxworks.jellyctrl.ui.components.CtrlProgressBar


/** Control playback on other Jellyfin clients (TV apps, browsers) signed in to this server. */
@Composable
fun RemoteScreen(adminView: Boolean = false) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val client = c.api
    val loader = rememberLoader("sessions-$adminView") {
        client.sessions(controllableOnly = !adminView).filter { it.deviceId != client.deviceId }
    }
    // Refreshed while the app is on screen; not in the background.
    WhileOnScreen(loader) { back ->
        if (back) loader.reload(silent = true)
        while (true) {
            delay(5000)
            loader.reload(silent = true)
        }
    }
    Scaffold(
        modifier = Modifier.pulseBackground(),
        contentWindowInsets = WindowInsets(0),
        containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
        topBar = { ScreenTopBar(if (adminView) stringResource(R.string.active_devices) else stringResource(R.string.control_another_device)) },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            LoadContent(loader) { sessions ->
                if (sessions.isEmpty()) {
                    MessageView(Icons.Outlined.Devices, stringResource(R.string.no_other_devices), stringResource(R.string.open_jellyfin_on_your_tv_or))
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(sessions, key = { it.id }) { s -> SessionCard(s, client, adminView) { loader.reload(silent = true) } }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionCard(s: SessionInfo, client: JellyfinClient, showUser: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var messageOpen by remember { mutableStateOf(false) }
    com.vknxworks.jellyctrl.ui.components.KeepRow(messageOpen)
    val np = s.nowPlayingItem

    fun cmd(block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }
                .onSuccess { onChanged() }
                .onFailure { Toast.makeText(context, it.friendlyMessage(), Toast.LENGTH_SHORT).show() }
        }
    }

    Card(
        Modifier.fillMaxWidth(),
        shape = com.vknxworks.jellyctrl.ui.theme.CtrlShapes.Card,
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = com.vknxworks.jellyctrl.ui.theme.CtrlColors.Surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, com.vknxworks.jellyctrl.ui.theme.CtrlColors.Outline),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Devices, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.deviceName ?: stringResource(R.string.device), fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(s.client, s.applicationVersion, if (showUser) s.userName else null, s.remoteEndPoint).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (s.supportsRemoteControl) {
                    IconButton(onClick = { messageOpen = true }) { Icon(Icons.AutoMirrored.Outlined.Message, stringResource(R.string.send_message)) }
                }
            }
            if (np != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(10.dp))) {
                        ArtImage(client.landscapeImage(np, 300), Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (np.type == "Episode") "${np.seriesName} · ${np.name}" else np.name.orEmpty(),
                            maxLines = textLines(2),
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        val pos = s.playState?.positionTicks?.ticksToMs() ?: 0
                        val dur = np.runTimeTicks?.ticksToMs() ?: 0
                        Text(
                            "${formatClock(pos)} / ${formatClock(dur)}" + (s.playState?.playMethod?.let { "  ·  $it" } ?: "") +
                                (s.transcodingInfo?.let { t -> "  ·  ${listOfNotNull(t.videoCodec, t.audioCodec).joinToString("/")}" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (dur > 0) {
                            CtrlProgressBar(progress = { (pos.toFloat() / dur).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), drawStopIndicator = {})
                        }
                    }
                }
                if (s.supportsMediaControl) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        IconButton(onClick = { cmd { client.sessionPlaystate(s.id, "PreviousTrack") } }) { Icon(Icons.Filled.SkipPrevious, stringResource(R.string.previous)) }
                        val paused = s.playState?.isPaused == true
                        IconButton(onClick = { cmd { client.sessionPlaystate(s.id, if (paused) "Unpause" else "Pause") } }) {
                            Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (paused) stringResource(R.string.play) else stringResource(R.string.pause))
                        }
                        IconButton(onClick = { cmd { client.sessionPlaystate(s.id, "Stop") } }) { Icon(Icons.Filled.Stop, stringResource(R.string.stop)) }
                        IconButton(onClick = { cmd { client.sessionPlaystate(s.id, "NextTrack") } }) { Icon(Icons.Filled.SkipNext, stringResource(R.string.next)) }
                    }
                }
            }
        }
    }

    if (messageOpen) {
        var text by remember { mutableStateOf("") }
        CtrlAlertDialog(
            onDismissRequest = { messageOpen = false },
            title = { Text(s.deviceName?.let { stringResource(R.string.message_x, it) } ?: stringResource(R.string.message_device)) },
            text = { CtrlTextField(text, { text = it }, label = { Text(stringResource(R.string.message)) }) },
            confirmButton = {
                TextButton(onClick = {
                    messageOpen = false
                    cmd { client.sessionMessage(s.id, "JellyCtrl", text) }
                }, enabled = text.isNotBlank()) { Text(stringResource(R.string.send)) }
            },
            dismissButton = { TextButton(onClick = { messageOpen = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
