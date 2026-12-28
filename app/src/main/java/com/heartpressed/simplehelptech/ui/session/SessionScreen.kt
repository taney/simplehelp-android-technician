package com.heartpressed.simplehelptech.ui.session

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.heartpressed.simplehelptech.console.ConsoleUiState
import com.heartpressed.simplehelptech.protocol.JavaKeyMapper
import com.heartpressed.simplehelptech.protocol.RemoteMachine
import com.heartpressed.simplehelptech.protocol.RemoteRestart
import com.heartpressed.simplehelptech.protocol.SHModifier
import com.heartpressed.simplehelptech.protocol.SHMsg
import com.heartpressed.simplehelptech.protocol.SplitLayout
import com.heartpressed.simplehelptech.session.BarPreferenceStore
import com.heartpressed.simplehelptech.session.SessionClient
import com.heartpressed.simplehelptech.session.SessionPerformance
import com.heartpressed.simplehelptech.session.SessionStatBand
import com.heartpressed.simplehelptech.session.SessionToolbarItem
import com.heartpressed.simplehelptech.session.SessionToolbarPreferences
import com.heartpressed.simplehelptech.session.SessionToolbarStore
import com.heartpressed.simplehelptech.session.ShortcutBarPreferences
import com.heartpressed.simplehelptech.session.ShortcutBarStore
import com.heartpressed.simplehelptech.session.ShortcutItem
import com.heartpressed.simplehelptech.toolbox.ToolboxClient
import com.heartpressed.simplehelptech.session.SessionInputMode
import com.heartpressed.simplehelptech.session.SessionLayoutMode
import com.heartpressed.simplehelptech.session.ZoomMode
import com.heartpressed.simplehelptech.terminal.ANSITerminal
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

@Composable
fun SessionScreen(
    session: SessionClient,
    console: ConsoleUiState,
    toolbox: ToolboxClient,
    username: String,
    onDisconnect: () -> Unit,
    onSwitchMachine: (RemoteMachine) -> Unit,
    pendingRestart: Boolean = false,
    onPendingRestartConsumed: () -> Boolean = { false },
    barStore: BarPreferenceStore,
) {
    val state by session.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showClipboard by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showTopCustomize by remember { mutableStateOf(false) }
    var showBottomCustomize by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }
    var toolbarPrefs by remember { mutableStateOf(SessionToolbarStore.load(barStore)) }
    var shortcutPrefs by remember { mutableStateOf(ShortcutBarStore.load(barStore)) }
    var latched by remember { mutableStateOf(setOf<ShortcutItem>()) }
    var machinePassword by remember { mutableStateOf(state.rememberedMachinePassword) }
    var rememberPassword by remember { mutableStateOf(true) }
    var monitorMenu by remember { mutableStateOf(false) }
    var splitFraction by remember { mutableFloatStateOf(SplitLayout.DEFAULT_FRACTION) }

    LaunchedEffect(state.isTerminated) {
        if (state.isTerminated) onDisconnect()
    }
    LaunchedEffect(state.clipboardText) {
        if (state.clipboardText.isNotBlank()) {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText("remote", state.clipboardText))
        }
    }
    LaunchedEffect(Unit) {
        delay(3500)
        session.setToolbarVisible(false)
    }
    LaunchedEffect(pendingRestart, state.status) {
        if (pendingRestart && state.status == "Connected" && onPendingRestartConsumed()) {
            session.rebootRemoteMachine()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .imePadding()
            .onPreviewKeyEvent { event ->
                handleHardwareKey(session, event.nativeKeyEvent, event.type == KeyEventType.KeyDown)
            },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val wide = maxWidth >= 700.dp
            when (state.layoutMode) {
                SessionLayoutMode.DESKTOP -> RemoteDesktopPane(session, Modifier.fillMaxSize())
                SessionLayoutMode.TERMINAL -> TerminalPane(session, Modifier.fillMaxSize())
                SessionLayoutMode.SPLIT -> {
                    if (landscape || wide) {
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val totalPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                            Row(Modifier.fillMaxSize()) {
                                RemoteDesktopPane(session, Modifier.weight(splitFraction).fillMaxHeight())
                                SplitDivider(vertical = true) { delta ->
                                    splitFraction = SplitLayout.desktopFraction(splitFraction, delta, totalPx)
                                }
                                TerminalPane(session, Modifier.weight(1f - splitFraction).fillMaxHeight())
                            }
                        }
                    } else {
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val totalPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                            Column(Modifier.fillMaxSize()) {
                                RemoteDesktopPane(session, Modifier.weight(splitFraction).fillMaxWidth())
                                SplitDivider(vertical = false) { delta ->
                                    splitFraction = SplitLayout.desktopFraction(splitFraction, delta, totalPx)
                                }
                                TerminalPane(session, Modifier.weight(1f - splitFraction).fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }

        Column(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.toolbarVisible) {
                ToolbarPill(
                    session = session,
                    preferences = toolbarPrefs,
                    onClipboard = { showClipboard = true },
                    onMenu = { showMenu = true },
                    onDisconnect = { session.endSession() },
                    onMonitors = { monitorMenu = true },
                    onRestart = { confirmRestart = true },
                    onCustomize = { showTopCustomize = true },
                    monitorCount = state.displays.size,
                )
            } else {
                Box(
                    Modifier
                        .background(Color(0xCC141820), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { session.setToolbarVisible(true) }
                        },
                ) {
                    Text("Show controls", color = Color.White, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            ConnectionStatsPill(state.performance)
            DropdownMenu(expanded = monitorMenu, onDismissRequest = { monitorMenu = false }) {
                state.displays.forEachIndexed { index, display ->
                    DropdownMenuItem(
                        text = { Text("Display ${index + 1} · ${display.logicalBounds.width}×${display.logicalBounds.height}") },
                        onClick = {
                            session.selectDisplay(index)
                            monitorMenu = false
                        },
                    )
                }
            }
        }

        if (state.keyboardVisible) {
            HiddenKeyboard(session, terminalMode = state.layoutMode != SessionLayoutMode.DESKTOP)
        }

        if (state.needsMachinePassword) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Machine password") },
                text = {
                    Column {
                        if (state.machinePasswordError) Text("The password was rejected.", color = MaterialTheme.colorScheme.error)
                        OutlinedTextField(
                            value = machinePassword,
                            onValueChange = { machinePassword = it },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = rememberPassword, onCheckedChange = { rememberPassword = it })
                            Text("Remember")
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { session.submitMachinePassword(machinePassword, rememberPassword) }) { Text("Unlock") }
                },
            )
        }

        if (showClipboard) {
            ClipboardSheet(
                remoteText = state.clipboardText,
                onDismiss = { showClipboard = false },
                onSend = { session.sendClipboard(it, paste = false) },
                onSendAndPaste = { session.sendClipboard(it, paste = true) },
                onFetch = { session.fetchClipboard() },
            )
        }

        if (!shortcutPrefs.collapsed && shortcutPrefs.visibleItems.isNotEmpty()) {
            ShortcutBar(
                preferences = shortcutPrefs,
                latched = latched,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp),
                onShortcut = { item ->
                    if (item.isModifier) {
                        latched = if (item in latched) latched - item else latched + item
                    } else {
                        session.sendShortcut(item, latched)
                    }
                },
                onCustomize = { showBottomCustomize = true },
            )
        }

        if (showTopCustomize) {
            BarCustomizeDialog(
                title = "Customize Top Toolbar",
                hint = "Choose which controls appear on the top toolbar. This layout is saved separately from the bottom buttons.",
                labels = toolbarPrefs.order.map { it.title },
                visible = toolbarPrefs.order.map { it !in toolbarPrefs.hidden },
                onToggle = { index ->
                    toolbarPrefs = toolbarPrefs.toggleHidden(toolbarPrefs.order[index])
                    SessionToolbarStore.save(toolbarPrefs, barStore)
                },
                onMove = { from, to ->
                    toolbarPrefs = toolbarPrefs.move(from, to)
                    SessionToolbarStore.save(toolbarPrefs, barStore)
                },
                onReset = {
                    toolbarPrefs = SessionToolbarPreferences.default
                    SessionToolbarStore.save(toolbarPrefs, barStore)
                },
                onDismiss = { showTopCustomize = false },
            )
        }
        if (showBottomCustomize) {
            BarCustomizeDialog(
                title = "Customize Bottom Buttons",
                hint = "Choose which shortcut buttons appear on the bottom bar. This layout is saved separately from the top toolbar.",
                labels = shortcutPrefs.order.map { it.title },
                visible = shortcutPrefs.order.map { it !in shortcutPrefs.hidden },
                onToggle = { index ->
                    shortcutPrefs = shortcutPrefs.toggleHidden(shortcutPrefs.order[index])
                    ShortcutBarStore.save(shortcutPrefs, barStore)
                },
                onMove = { from, to ->
                    shortcutPrefs = shortcutPrefs.move(from, to)
                    ShortcutBarStore.save(shortcutPrefs, barStore)
                },
                onReset = {
                    shortcutPrefs = ShortcutBarPreferences.default
                    ShortcutBarStore.save(shortcutPrefs, barStore)
                },
                onDismiss = { showBottomCustomize = false },
            )
        }
        if (confirmRestart) {
            val name = state.machineTitle.ifBlank { session.launch.title }
            AlertDialog(
                onDismissRequest = { confirmRestart = false },
                title = { Text("Restart $name?") },
                text = {
                    Column {
                        Text(RemoteRestart.confirmationMessage(name))
                        if (state.rebootStatus.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(state.rebootStatus)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmRestart = false
                        session.rebootRemoteMachine()
                    }) { Text("Restart Machine") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            confirmRestart = false
                            session.sendTerminalRestartFallback()
                        }) { Text("Restart via Terminal") }
                        TextButton(onClick = { confirmRestart = false }) { Text("Cancel") }
                    }
                },
            )
        }

        if (showMenu) {
            SessionMenuSheet(
                session = session,
                console = console,
                toolbox = toolbox,
                username = username,
                onDismiss = { showMenu = false },
                onSwitchMachine = { machine ->
                    showMenu = false
                    onSwitchMachine(machine)
                },
            )
        }
    }
}

@Composable
private fun SplitDivider(vertical: Boolean, onDrag: (Float) -> Unit) {
    val handle = Modifier
        .background(Color(0xFF2A3550))
        .then(
            if (vertical) {
                Modifier
                    .width(10.dp)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, drag ->
                            change.consume()
                            onDrag(drag)
                        }
                    }
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, drag ->
                            change.consume()
                            onDrag(drag)
                        }
                    }
            },
        )
    Box(handle, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .background(Color(0xFF8B5CFF), RoundedCornerShape(4.dp))
                .then(if (vertical) Modifier.width(4.dp).height(42.dp) else Modifier.height(4.dp).width(42.dp)),
        )
    }
}

@Composable
private fun ToolbarPill(
    session: SessionClient,
    preferences: SessionToolbarPreferences,
    onClipboard: () -> Unit,
    onMenu: () -> Unit,
    onDisconnect: () -> Unit,
    onMonitors: () -> Unit,
    onRestart: () -> Unit,
    onCustomize: () -> Unit,
    monitorCount: Int,
) {
    val state by session.state.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .height(52.dp)
            .background(Color(0xF2141820), RoundedCornerShape(28.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        preferences.visibleItems.forEach { item ->
            when (item) {
                SessionToolbarItem.INPUT_MODE -> PillChip(if (state.inputMode == SessionInputMode.TRACKPAD) "Trackpad" else "Direct") {
                    session.setInputMode(if (state.inputMode == SessionInputMode.TRACKPAD) SessionInputMode.DIRECT else SessionInputMode.TRACKPAD)
                }
                SessionToolbarItem.KEYBOARD -> PillChip("Keyboard") { session.setKeyboardVisible(!state.keyboardVisible) }
                SessionToolbarItem.CAD -> PillChip("CAD") { session.sendCAD() }
                SessionToolbarItem.FIT -> PillChip(if (state.zoomMode == ZoomMode.FIT) "Fit" else "1:1") {
                    session.setZoomMode(if (state.zoomMode == ZoomMode.FIT) ZoomMode.ONE_TO_ONE else ZoomMode.FIT)
                }
                SessionToolbarItem.DESKTOP -> PillChip("Desktop") { session.showDesktop() }
                SessionToolbarItem.TERMINAL -> PillChip("Terminal") { session.openTerminal() }
                SessionToolbarItem.SPLIT -> PillChip("Split") { session.openSplitTerminal() }
                SessionToolbarItem.MONITORS -> if (monitorCount > 1) PillChip("Monitors", onMonitors)
                SessionToolbarItem.CLIPBOARD -> PillChip("Clipboard", onClipboard)
                SessionToolbarItem.MENU -> PillChip("Menu", onMenu)
                SessionToolbarItem.RESTART -> PillChip("Restart", onRestart)
                SessionToolbarItem.DISCONNECT -> PillChip("Disconnect", onDisconnect)
            }
        }
        PillChip("Customize", onCustomize)
        IconButton(onClick = { session.setToolbarVisible(false) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Hide toolbar", tint = Color.White)
        }
    }
}

@Composable
private fun ShortcutBar(
    preferences: ShortcutBarPreferences,
    latched: Set<ShortcutItem>,
    modifier: Modifier,
    onShortcut: (ShortcutItem) -> Unit,
    onCustomize: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .background(Color(0xF2141820), RoundedCornerShape(24.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        preferences.visibleItems.forEach { item ->
            FilterChip(
                selected = item in latched,
                onClick = { onShortcut(item) },
                label = { Text(item.title, maxLines = 1, color = Color.White) },
            )
        }
        FilterChip(selected = false, onClick = onCustomize, label = { Text("Customize", maxLines = 1, color = Color.White) })
    }
}

@Composable
private fun BarCustomizeDialog(
    title: String,
    hint: String,
    labels: List<String>,
    visible: List<Boolean>,
    onToggle: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                labels.forEachIndexed { index, label ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { if (index > 0) onMove(index, index - 1) }, enabled = index > 0) { Text("Up") }
                        TextButton(onClick = { if (index < labels.lastIndex) onMove(index, index + 2) }, enabled = index < labels.lastIndex) { Text("Down") }
                        Switch(checked = visible.getOrElse(index) { true }, onCheckedChange = { onToggle(index) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = onReset) { Text("Reset") } },
    )
}

@Composable
internal fun ConnectionStatsPill(performance: SessionPerformance) {
    Row(
        modifier = Modifier
            .background(Color(0xF2141820), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            performance.latencyText,
            color = colorForStatBand(performance.latencyBand),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text("·", color = Color(0xFFC5CEE0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(
            performance.frameRateText,
            color = colorForStatBand(performance.frameRateBand),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

internal fun colorForStatBand(band: SessionStatBand): Color = when (band) {
    SessionStatBand.GOOD -> Color(0xFF3DDC97)
    SessionStatBand.FAIR -> Color(0xFFFFD166)
    SessionStatBand.POOR -> Color(0xFFFF6B7A)
    SessionStatBand.NEUTRAL -> Color(0xFFC5CEE0)
}

@Composable
private fun PillChip(label: String, onClick: () -> Unit) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = { Text(label, maxLines = 1, color = Color.White) },
    )
}

@Composable
private fun RemoteDesktopPane(session: SessionClient, modifier: Modifier) {
    val state by session.state.collectAsStateWithLifecycle()
    val bitmap = remember(state.framebufferGeneration) { session.framebuffer.copyBitmap() }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var pinch by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(state.zoomMode) {
        pinch = 1f
        panX = 0f
        panY = 0f
    }

    BoxWithConstraints(modifier.background(Color(0xFF0A0D14))) {
        val viewW = constraints.maxWidth.toFloat()
        val viewH = constraints.maxHeight.toFloat()
        val fbW = session.framebuffer.width.coerceAtLeast(1).toFloat()
        val fbH = session.framebuffer.height.coerceAtLeast(1).toFloat()
        val fitScale = min(viewW / fbW, viewH / fbH)
        val baseScale = if (state.zoomMode == ZoomMode.FIT) fitScale else 1f
        val scale = (baseScale * pinch).coerceIn(0.2f, 8f)
        val drawnW = fbW * scale
        val drawnH = fbH * scale
        val originX = if (state.zoomMode == ZoomMode.FIT && pinch == 1f) (viewW - drawnW) / 2f else panX
        val originY = if (state.zoomMode == ZoomMode.FIT && pinch == 1f) (viewH - drawnH) / 2f else panY

        fun toRemote(offset: Offset): Pair<Int, Int> {
            val x = ((offset.x - originX) / scale).toInt()
            val y = ((offset.y - originY) / scale).toInt()
            return x to y
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(state.inputMode, state.zoomMode, state.framebufferGeneration) {
                    detectTapGestures(
                        onTap = { offset ->
                            session.setToolbarVisible(true)
                            val point = if (state.inputMode == SessionInputMode.TRACKPAD) {
                                session.state.value.cursorX.toInt() to session.state.value.cursorY.toInt()
                            } else {
                                toRemote(offset)
                            }
                            session.sendMouseMove(point.first, point.second)
                            session.sendMouseButton(true, SHMsg.buttonLeft, 0, point.first, point.second)
                            session.sendMouseButton(false, SHMsg.buttonLeft, 0, point.first, point.second)
                        },
                        onLongPress = { offset ->
                            val point = if (state.inputMode == SessionInputMode.DIRECT) toRemote(offset) else {
                                session.state.value.cursorX.toInt() to session.state.value.cursorY.toInt()
                            }
                            session.sendMouseButton(true, SHMsg.buttonRight, 2, point.first, point.second)
                            session.sendMouseButton(false, SHMsg.buttonRight, 2, point.first, point.second)
                        },
                    )
                }
                .pointerInput(state.inputMode, state.zoomMode) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        if (state.inputMode == SessionInputMode.TRACKPAD) {
                            val nx = (session.state.value.cursorX + drag.x / scale).toInt()
                            val ny = (session.state.value.cursorY + drag.y / scale).toInt()
                            session.sendMouseMove(nx, ny)
                        } else {
                            val point = toRemote(change.position)
                            session.sendMouseMove(point.first, point.second)
                        }
                    }
                }
                .pointerInput(state.zoomMode, state.layoutMode) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        pinch = (pinch * zoom).coerceIn(0.4f, 6f)
                        panX += pan.x
                        panY += pan.y
                    }
                },
        ) {
            if (bitmap != null) {
                val image = bitmap.asImageBitmap()
                withTransform({
                    translate(originX, originY)
                    scale(scale, scale, pivot = Offset.Zero)
                }) {
                    drawImage(
                        image = image,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(fbW.toInt(), fbH.toInt()),
                    )
                }
            }
            if (state.inputMode == SessionInputMode.TRACKPAD) {
                val cx = originX + state.cursorX * scale
                val cy = originY + state.cursorY * scale
                drawPointer(Offset(cx, cy))
                val age = System.currentTimeMillis() - state.clickRipple
                if (age in 0..350) {
                    val radius = 8f + age / 12f
                    drawCircle(Color.White.copy(alpha = 1f - age / 350f), radius, Offset(cx, cy), style = Stroke(2.5f))
                }
            }
        }

        Text(
            state.status,
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(Color(0x99000000), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPointer(tip: Offset) {
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x + 1.5f, tip.y + 18f)
        lineTo(tip.x + 6.5f, tip.y + 13.5f)
        lineTo(tip.x + 12.5f, tip.y + 24f)
        lineTo(tip.x + 16.5f, tip.y + 22f)
        lineTo(tip.x + 10.5f, tip.y + 12f)
        lineTo(tip.x + 18f, tip.y + 12f)
        close()
    }
    drawPath(path, Color.Black)
    drawPath(path, Color.White, style = Stroke(width = 1.6f))
}

@Composable
private fun TerminalPane(session: SessionClient, modifier: Modifier) {
    val state by session.state.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val fontSizeSp = 13f
    val paint = remember {
        AndroidPaint().apply {
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
    }
    Column(modifier.background(Color.Black)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Terminal · ${state.terminalBytesReceived} B",
                color = Color.White,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .background(Color(0xFF141820), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            Spacer(Modifier.width(8.dp))
            FilterChip(selected = false, onClick = { session.restartTerminal() }, label = { Text("Restart", maxLines = 1) })
        }
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val fontPx = with(density) { fontSizeSp.sp.toPx() }
            paint.textSize = fontPx
            val glyphW = paint.measureText("W").coerceAtLeast(1f)
            val glyphH = (paint.fontMetrics.bottom - paint.fontMetrics.top).coerceAtLeast(fontPx)
            val (rows, cols) = ANSITerminal.gridFor(widthPx, heightPx, glyphW, glyphH)
            LaunchedEffect(rows, cols, state.layoutMode) {
                session.startTerminalIfNeeded()
                session.resizeTerminal(rows, cols)
            }
            val hScroll = rememberScrollState()
            val vScroll = rememberScrollState()
            val revision = state.terminalRevision
            Column(
                Modifier
                    .fillMaxSize()
                    .horizontalScroll(hScroll)
                    .verticalScroll(vScroll)
                    .padding(4.dp),
            ) {
                val terminal = session.terminal
                for (r in 0 until terminal.rows) {
                    val line = terminal.grid.getOrNull(r)
                    if (line != null) {
                        Row {
                            for (cell in line) {
                                Text(
                                    text = cell.character.toString(),
                                    color = Color(cell.foreground),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = fontSizeSp.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.background(Color(cell.background)),
                                )
                            }
                        }
                    }
                }
                // Keep revision referenced so recomposition tracks feeds.
                if (revision < 0) Text("")
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuickKey("Ctrl+C") { session.sendTerminal("\u0003") }
            QuickKey("Tab") { session.sendTerminal("\t") }
            QuickKey("Esc") { session.sendTerminal("\u001B") }
            QuickKey("Up") { session.sendTerminal("\u001B[A") }
            QuickKey("Down") { session.sendTerminal("\u001B[B") }
            QuickKey("A+") { session.terminal.fontSize = (session.terminal.fontSize + 1f).coerceAtMost(22f) }
            QuickKey("A-") { session.terminal.fontSize = (session.terminal.fontSize - 1f).coerceAtLeast(10f) }
            QuickKey("Keyboard") { session.setKeyboardVisible(!state.keyboardVisible) }
        }
    }
}

@Composable
private fun QuickKey(label: String, onClick: () -> Unit) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = {
            Text(label, maxLines = 1, overflow = TextOverflow.Clip, softWrap = false)
        },
    )
}

@Composable
private fun HiddenKeyboard(session: SessionClient, terminalMode: Boolean) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var value by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    BasicTextField(
        value = value,
        onValueChange = { next ->
            if (next.length > value.length) {
                val added = next.removePrefix(value)
                if (terminalMode) session.sendTerminal(added) else session.sendUnicode(added)
            } else if (next.length < value.length) {
                if (terminalMode) session.sendTerminal("\u007F") else session.sendMappedKey(JavaKeyMapper.backspace, true, 0, true)
            }
            value = ""
        },
        modifier = Modifier
            .size(1.dp)
            .focusRequester(focus),
        textStyle = TextStyle(color = Color.Transparent),
    )
}

private fun handleHardwareKey(session: SessionClient, event: AndroidKeyEvent, down: Boolean): Boolean {
    val modifier = buildModifier(event)
    val special = when (event.keyCode) {
        AndroidKeyEvent.KEYCODE_ENTER -> JavaKeyMapper.enter
        AndroidKeyEvent.KEYCODE_DEL -> JavaKeyMapper.backspace
        AndroidKeyEvent.KEYCODE_TAB -> JavaKeyMapper.tab
        AndroidKeyEvent.KEYCODE_ESCAPE -> JavaKeyMapper.escape
        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> JavaKeyMapper.left
        AndroidKeyEvent.KEYCODE_DPAD_UP -> JavaKeyMapper.up
        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> JavaKeyMapper.right
        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> JavaKeyMapper.down
        AndroidKeyEvent.KEYCODE_FORWARD_DEL -> JavaKeyMapper.delete
        AndroidKeyEvent.KEYCODE_MOVE_HOME -> JavaKeyMapper.home
        AndroidKeyEvent.KEYCODE_MOVE_END -> JavaKeyMapper.end
        AndroidKeyEvent.KEYCODE_PAGE_UP -> JavaKeyMapper.pageUp
        AndroidKeyEvent.KEYCODE_PAGE_DOWN -> JavaKeyMapper.pageDown
        else -> null
    }
    if (special != null) {
        session.sendMappedKey(special, down, modifier, andRelease = false)
        return true
    }
    val unicode = event.unicodeChar
    if (unicode > 0 && !event.isCtrlPressed && !event.isAltPressed) {
        if (down) session.sendUnicode(String(Character.toChars(unicode)), modifier)
        return true
    }
    val ch = event.unicodeChar.toChar()
    val vk = JavaKeyMapper.vk(ch)
    if (vk != null) {
        session.sendMappedKey(vk, down, modifier)
        return true
    }
    return false
}

private fun buildModifier(event: AndroidKeyEvent): Int {
    var mask = 0
    if (event.isShiftPressed) mask = mask or SHModifier.shift
    if (event.isCtrlPressed) mask = mask or SHModifier.ctrl
    if (event.isAltPressed) mask = mask or SHModifier.alt
    if (event.isMetaPressed) mask = mask or SHModifier.meta
    return mask
}
