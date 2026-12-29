package com.vknxworks.jellyctrl.ui.components
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.vknxworks.jellyctrl.ui.theme.glass
import com.vknxworks.jellyctrl.ui.theme.islandToggle
import com.vknxworks.jellyctrl.ui.theme.islandTrack
import com.vknxworks.jellyctrl.ui.theme.islandBar
import com.vknxworks.jellyctrl.ui.theme.islandInset

import com.vknxworks.jellyctrl.ui.theme.pulseBackground
import androidx.compose.ui.draw.shadow
import com.vknxworks.jellyctrl.ui.theme.PulseColors
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.ui.nav.LocalNavigator
import com.vknxworks.jellyctrl.ui.nav.ProfileRoute
import com.vknxworks.jellyctrl.ui.nav.TabItem
import com.vknxworks.jellyctrl.ui.theme.CtrlColors
import com.vknxworks.jellyctrl.ui.theme.CtrlShapes
import com.vknxworks.jellyctrl.ui.theme.CtrlType
import com.vknxworks.jellyctrl.ui.theme.Gutter

// Shared components of the Ctrl / Signal look. Every screen builds on these.

// ---------- Small pieces ----------

/** "JELLY/CTRL": JetBrains Mono, the slash in the accent colour. */
@Composable
fun CtrlWordmark(modifier: Modifier = Modifier, name: String = "JELLY") {
    androidx.compose.material3.Text(name.lowercase().replaceFirstChar { it.uppercase() } + "Ctrl", modifier = modifier, style = androidx.compose.material3.MaterialTheme.typography.titleSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Mono section label, upper case and spaced out. */
@Composable
fun CtrlSectionLabel(text: String, modifier: Modifier = Modifier, color: Color = CtrlColors.Muted, strong: Boolean = false) {
    Text(
        text.uppercase(),
        style = if (strong) CtrlType.LabelStrong else CtrlType.Label,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** 8dp square status dot. */
@Composable
fun CtrlStatusDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CtrlShapes.Dot).background(color))
}

/** A 1dp list divider along the top edge. */
@Composable
fun Modifier.ctrlTopDivider(color: Color = CtrlColors.Divider): Modifier = drawBehind {
    drawRect(color, size = Size(size.width, 1.dp.toPx()))
}

/** Surface fill with the 1dp card border. */
@Composable
fun Modifier.ctrlSurface(shape: Shape = CtrlShapes.Card, color: Color = CtrlColors.Surface, border: Color = CtrlColors.Outline): Modifier =
    clip(shape).background(color).border(1.dp, border, shape)

// ---------- Square buttons and the profile avatar ----------

/** 44dp rounded-square icon button: surface fill and a hairline border. */
@Composable
fun CtrlIconSquare(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    shape: Shape = CtrlShapes.Control,
    container: Color = CtrlColors.Surface,
    content: Color = CtrlColors.Text,
    border: Color? = CtrlColors.ControlOutline,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(container)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (enabled) Modifier else Modifier.alpha(0.4f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, Modifier.size(iconSize), tint = content)
    }
}

/**
 * The signed-in user's picture (or initials) in a 44dp rounded square; tapping it opens the You page,
 * where the settings live. A small accent square shows while signed in to a server.
 */
@Composable
fun CtrlAvatarButton(modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val session by LocalContext.current.container.sessions.active.collectAsStateWithLifecycle()
    val acc = session?.account
    val client = session?.client
    val you = stringResource(R.string.you)
    Box(modifier.size(44.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CtrlShapes.Control)
                .background(CtrlColors.Surface)
                .border(1.dp, CtrlColors.ControlOutline, CtrlShapes.Control)
                .clickable(role = Role.Button, onClickLabel = you) { nav.navigate(ProfileRoute) }
                .semantics { contentDescription = you },
            contentAlignment = Alignment.Center,
        ) {
            when {
                acc?.userImageTag != null && client != null ->
                    ArtImage(client.userImageUrl(acc.userId, acc.userImageTag), Modifier.fillMaxSize())
                acc != null && acc.userName.isNotEmpty() ->
                    Text(initials(acc.userName), style = MaterialTheme.typography.labelLarge, color = CtrlColors.Text)
                else -> Icon(Icons.Outlined.AccountCircle, null, Modifier.size(22.dp), tint = CtrlColors.Muted)
            }
        }
        if (session != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 3.dp, y = 3.dp)
                    .size(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(CtrlColors.Background)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(CtrlColors.Accent),
            )
        }
    }
}

/** Up to two initials, e.g. "alice" -> "AL", "Alice Smith" -> "AS". */
fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.size >= 2 -> (parts[0].take(1) + parts[1].take(1)).uppercase()
        else -> name.trim().take(2).uppercase()
    }
}

// ---------- Top bars ----------

/** Main-tab top bar: wordmark on the left, optional actions, then the profile avatar. No colour fill. */
@Composable
fun CtrlTopBar(
    modifier: Modifier = Modifier,
    padded: Boolean = true,
    showProfile: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = if (padded) Gutter else 0.dp)
            .padding(top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CtrlWordmark()
        Spacer(Modifier.weight(1f))
        trailing()
        if (showProfile) CtrlAvatarButton()
    }
}

/** Top bar for pushed screens: square back button and the title in the system font. Handles the status bar inset. */
@Composable
fun CtrlSubTopBar(
    title: String,
    showBack: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val nav = LocalNavigator.current
    Row(
        Modifier
            .fillMaxWidth()
            .pulseBackground()
            .statusBarsPadding()
            .heightIn(min = 68.dp)
            .padding(start = Gutter, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            CtrlIconSquare(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = nav::back)
            Spacer(Modifier.width(14.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CompositionLocalProvider(LocalContentColor provides CtrlColors.Muted) { actions() }
    }
}

// ---------- Cards ----------

/** Secondary card: surface fill, 1dp border, 22dp corners. */
@Composable
fun CtrlCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .glass()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding).islandInset(padding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** The one most important thing on a screen: accent fill with near-black content and 26dp corners. */
@Composable
fun CtrlHeroCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides CtrlColors.Text) {
        Column(
            modifier
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

// ---------- Buttons ----------

/** Primary button: accent fill, near-black text, 56dp tall for main actions. */
@Composable
fun CtrlButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    container: Color = PulseColors.Strong,
    content: Color = PulseColors.OnStrong,
    minHeight: Dp = 56.dp,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = minHeight),
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = CtrlColors.Raised,
            disabledContentColor = CtrlColors.Inactive,
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Secondary button: surface fill and a 1dp border. */
@Composable
fun CtrlSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    minHeight: Dp = 56.dp,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = minHeight),
        shape = CtrlShapes.MainButton,
        border = BorderStroke(1.dp, CtrlColors.ControlOutline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CtrlColors.Surface,
            contentColor = CtrlColors.Text,
            disabledContainerColor = CtrlColors.Surface,
            disabledContentColor = CtrlColors.Inactive,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Switch ----------

/**
 * Rounded-rectangle switch, 52x32dp: accent track and near-black knob when on, grey when off.
 * Announced as a switch to TalkBack. With [onCheckedChange] null it only shows the state (the row handles taps).
 */
@Composable
fun CtrlSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val track by animateColorAsState(if (checked) CtrlColors.Accent else CtrlColors.SwitchTrackOff, label = "switch-track")
    val knob by animateColorAsState(if (checked) Color.White else CtrlColors.SwitchKnobOff, label = "switch-knob")
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium), label = "switch-x")
    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = islandToggle(onCheckedChange))
    } else {
        // The surrounding row is the toggleable switch; this is only its picture.
        Modifier
    }
    Box(
        modifier
            .then(if (onCheckedChange != null) Modifier.minimumInteractiveComponentSize() else Modifier)
            .then(toggle)
            .then(if (enabled) Modifier else Modifier.alpha(0.4f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 52.dp, height = 32.dp)
                .clip(RoundedCornerShape(percent = 50))
                .islandTrack(checked, track)
                .padding(4.dp),
        ) {
            Box(Modifier.offset(x = x).size(24.dp).clip(RoundedCornerShape(percent = 50)).background(knob))
        }
    }
}

// ---------- Progress ----------

/** 6dp progress bar with 3dp corners. Light fill by default; pass the accent for the main figure. */
@Composable
fun CtrlProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = CtrlColors.ProgressFill,
    trackColor: Color = CtrlColors.ProgressTrack,
    @Suppress("UNUSED_PARAMETER") drawStopIndicator: (DrawScope.() -> Unit)? = null,
) {
    val p = progress().coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(trackColor)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f) },
    ) {
        Box(Modifier.fillMaxWidth(p).fillMaxHeight().background(color))
    }
}

// ---------- Text fields ----------

@Composable
fun ctrlTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = CtrlColors.Surface,
    unfocusedContainerColor = CtrlColors.Surface,
    disabledContainerColor = CtrlColors.Surface,
    errorContainerColor = CtrlColors.Surface,
    focusedBorderColor = CtrlColors.AccentText,
    unfocusedBorderColor = CtrlColors.ControlOutline,
    disabledBorderColor = CtrlColors.Outline,
    cursorColor = CtrlColors.AccentText,
    focusedLabelColor = CtrlColors.AccentText,
    unfocusedLabelColor = CtrlColors.Muted,
    focusedTextColor = CtrlColors.Text,
    unfocusedTextColor = CtrlColors.Text,
    focusedPlaceholderColor = CtrlColors.Muted,
    unfocusedPlaceholderColor = CtrlColors.Muted,
    focusedLeadingIconColor = CtrlColors.Muted,
    unfocusedLeadingIconColor = CtrlColors.Muted,
    focusedTrailingIconColor = CtrlColors.Muted,
    unfocusedTrailingIconColor = CtrlColors.Muted,
)

/** Text field: surface fill, 1dp border, 16dp corners; accent border and cursor when focused. */
@Composable
fun CtrlTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape = CtrlShapes.Field,
    colors: TextFieldColors = ctrlTextFieldColors(),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = shape,
        colors = colors,
    )
}

// ---------- Dialogs, sheets and list rows ----------

/** Alert dialog in the Signal style: surface fill, 26dp corners, 1dp border. Same slots as Material's AlertDialog. */
@Composable
fun CtrlAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
    // The text scrolls when large letters leave too little room. Not for a text with its own scrolling. On a low
    // screen (a phone on its side) every text scrolls, together with the title.
    scrolls: Boolean = false,
) {
    val low = text != null && with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
    // Wider on a low screen: more of the text is in sight, and a button's words stay together.
    val room = if (!low) properties else DialogProperties(
        dismissOnBackPress = properties.dismissOnBackPress,
        dismissOnClickOutside = properties.dismissOnClickOutside,
        securePolicy = properties.securePolicy,
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = properties.decorFitsSystemWindows,
    )
    BasicAlertDialog(onDismissRequest = onDismissRequest, modifier = if (low) modifier.padding(horizontal = 16.dp) else modifier, properties = room) {
        Surface(
            shape = CtrlShapes.Dialog,
            color = CtrlColors.Surface,
            contentColor = CtrlColors.Text,
            border = BorderStroke(1.dp, CtrlColors.Outline),
        ) {
            Column(Modifier.padding(24.dp)) {
                if (icon != null && !low) {
                    Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)) {
                        CompositionLocalProvider(LocalContentColor provides CtrlColors.AccentText) { icon() }
                    }
                }
                if (title != null && !low) {
                    Box(Modifier.align(if (icon == null) Alignment.Start else Alignment.CenterHorizontally).padding(bottom = 14.dp)) {
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
                    }
                }
                if (text != null) {
                    Column(
                        Modifier.weight(1f, fill = false).align(Alignment.Start).padding(bottom = 22.dp)
                            .then(if (scrolls || low) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                    ) {
                        if (low && title != null) {
                            ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
                            Spacer(Modifier.height(12.dp))
                        }
                        CompositionLocalProvider(LocalContentColor provides CtrlColors.Muted) {
                            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                // A list or a text that scrolls by itself needs a limit inside the scrolling one.
                                if (low) Column(Modifier.heightIn(max = 4000.dp)) { text() } else text()
                            }
                        }
                    }
                }
                // Under each other when they don't fit beside each other, so that no word is broken.
                FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

/** Bottom sheet in the Signal style: surface fill and 26dp top corners, no outline. */
@Composable
fun CtrlSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        // No border here: ModalBottomSheet applies this modifier before its own offset, so a border
        // would be drawn in the wrong place (a grey box across the sheet). The scrim separates it.
        modifier = modifier,
        shape = CtrlShapes.SheetTop,
        containerColor = CtrlColors.Surface,
        contentColor = CtrlColors.Text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CtrlColors.ControlOutline) },
        content = content,
    )
}

/** Plain list row with a 1dp top divider, no fill. Same slots as Material's ListItem. */
@Composable
fun CtrlListItem(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overlineContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    ListItem(
        headlineContent = headlineContent,
        modifier = modifier.ctrlTopDivider(),
        overlineContent = overlineContent,
        supportingContent = supportingContent,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = CtrlColors.Text,
            supportingColor = CtrlColors.Muted,
            overlineColor = CtrlColors.Muted,
            leadingIconColor = CtrlColors.Muted,
            trailingIconColor = CtrlColors.Muted,
        ),
    )
}

/** Hides the first row's top divider inside a card, so dividers only sit between rows. */
fun Modifier.hideFirstDivider(): Modifier = layout { measurable, constraints ->
    val shift = 1.dp.roundToPx()
    val p = measurable.measure(constraints)
    layout(p.width, (p.height - shift).coerceAtLeast(0)) { p.place(0, -shift) }
}

// ---------- Bottom navigation ----------

/**
 * Floating bottom bar: 64dp tall, 22dp corners, surface at 92% with a 1dp border.
 * The selected tab is an accent rounded rectangle with icon and label; the others show only their icon.
 */
@Composable
fun CtrlBottomBar(
    items: List<TabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    // Pulse: a floating pill only as wide as its tabs, centred, translucent, with a soft shadow.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        // What is left for the selected tab's name: the bar's width less its padding, the other tabs and this tab's icon.
        val labelStyle = MaterialTheme.typography.labelLarge
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val labelRoom = constraints.maxWidth - with(androidx.compose.ui.platform.LocalDensity.current) { (12 + (items.size - 1) * 50 + 36 + 20 + 14).dp.roundToPx() }
        Row(
            Modifier
                .shadow(24.dp, RoundedCornerShape(percent = 50), ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
                .height(60.dp)
                .clip(RoundedCornerShape(percent = 50))
                .islandBar()
                .padding(horizontal = 6.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEachIndexed { i, item ->
                val selected = i == selectedIndex
                val shape = RoundedCornerShape(percent = 50)
                // The selected tab's label gives way first (big fonts, display size, long translations): the other
                // tabs keep their 48 dp and are never squeezed out of the bar.
                // Measured each time, never remembered: a name that didn't fit once (while the bar was still settling) isn't lost.
                val labelFits = !selected || measurer.measure(item.label, labelStyle, maxLines = 1, softWrap = false).size.width <= labelRoom
                Row(
                    (if (selected) Modifier.weight(1f, fill = false) else Modifier)
                        .height(48.dp)
                        .widthIn(min = 48.dp)
                        .clip(shape)
                        .background(if (selected) PulseColors.TabFill else Color.Transparent)
                        .selectable(
                            selected = selected,
                            onClick = {
                                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(i)
                            },
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true),
                        )
                        .padding(horizontal = if (selected) 18.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        if (selected) item.selectedIcon else item.icon,
                        contentDescription = if (selected) null else item.label,
                        tint = if (selected) PulseColors.TabInk else CtrlColors.Muted,
                        modifier = Modifier.size(20.dp),
                    )
                    // The label only when it fits whole (a cut-off label helps nobody); the tab keeps its name for TalkBack.
                    if (selected && labelFits) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            item.label, style = MaterialTheme.typography.labelLarge, color = PulseColors.TabInk, maxLines = 1, softWrap = false,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
        }
    }
}

// ---------- Popup menus ----------

/**
 * Popup menu in the Signal style: flat surface of the current palette, 16dp corners, 1dp card border and
 * no shadow or tonal tint (Material's shadow drew a grey box inside the popup window). Same slots as
 * Material's DropdownMenu.
 */
@Composable
fun CtrlDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: androidx.compose.ui.unit.DpOffset = androidx.compose.ui.unit.DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        shape = RoundedCornerShape(16.dp),
        containerColor = CtrlColors.Surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, CtrlColors.Outline),
        content = content,
    )
}

/** Item colours for popup menus: palette text, muted icons, the disabled colour when disabled. */
@Composable
fun ctrlMenuItemColors(): androidx.compose.material3.MenuItemColors = androidx.compose.material3.MenuDefaults.itemColors(
    textColor = CtrlColors.Text,
    leadingIconColor = CtrlColors.Muted,
    trailingIconColor = CtrlColors.Muted,
    disabledTextColor = CtrlColors.Inactive,
    disabledLeadingIconColor = CtrlColors.Inactive,
    disabledTrailingIconColor = CtrlColors.Inactive,
)
