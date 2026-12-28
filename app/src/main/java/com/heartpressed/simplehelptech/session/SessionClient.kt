package com.heartpressed.simplehelptech.session

import com.heartpressed.simplehelptech.auth.AuthClient
import com.heartpressed.simplehelptech.auth.CookiePersistence
import com.heartpressed.simplehelptech.console.TechUser
import com.heartpressed.simplehelptech.net.WebTechSocket
import com.heartpressed.simplehelptech.net.WebTechSocketListener
import com.heartpressed.simplehelptech.net.WebTechSocketState
import com.heartpressed.simplehelptech.protocol.DisplayGeometry
import com.heartpressed.simplehelptech.protocol.ElevationAndRun
import com.heartpressed.simplehelptech.protocol.JavaKeyMapper
import com.heartpressed.simplehelptech.protocol.JsonCodec
import com.heartpressed.simplehelptech.protocol.JsonValue
import com.heartpressed.simplehelptech.protocol.MouseMapping
import com.heartpressed.simplehelptech.protocol.PlaneMultiplexer
import com.heartpressed.simplehelptech.protocol.RemoteDisplay
import com.heartpressed.simplehelptech.protocol.RemoteOSKind
import com.heartpressed.simplehelptech.protocol.RemoteRestart
import com.heartpressed.simplehelptech.protocol.SHModifier
import com.heartpressed.simplehelptech.protocol.SHMsg
import com.heartpressed.simplehelptech.protocol.SHPC
import com.heartpressed.simplehelptech.protocol.SHPlane
import com.heartpressed.simplehelptech.protocol.SHWBDecoder
import com.heartpressed.simplehelptech.protocol.ScreenTile
import com.heartpressed.simplehelptech.protocol.SessionMessages
import com.heartpressed.simplehelptech.terminal.ANSITerminal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

enum class SessionInputMode { TRACKPAD, DIRECT }
enum class SessionLayoutMode { DESKTOP, TERMINAL, SPLIT }
enum class ZoomMode { FIT, ONE_TO_ONE }

data class SessionLaunch(
    val targetID: String,
    val title: String,
    val osHint: String,
)

data class SessionUiState(
    val status: String = "Connecting",
    val machineTitle: String = "",
    val hostname: String = "",
    val osName: String = "",
    val displays: List<RemoteDisplay> = emptyList(),
    val selectedDisplayIndex: Int = 0,
    val framebufferGeneration: Int = 0,
    val needsMachinePassword: Boolean = false,
    val machinePasswordError: Boolean = false,
    val rememberedMachinePassword: String = "",
    val layoutMode: SessionLayoutMode = SessionLayoutMode.DESKTOP,
    val inputMode: SessionInputMode = SessionInputMode.TRACKPAD,
    val zoomMode: ZoomMode = ZoomMode.FIT,
    val cursorX: Float = 40f,
    val cursorY: Float = 40f,
    val clickRipple: Long = 0L,
    val terminalBytesReceived: Int = 0,
    val terminalRevision: Int = 0,
    val cadStatus: String = "",
    val rebootStatus: String = "",
    val clipboardText: String = "",
    val isTerminated: Boolean = false,
    val connectionFailed: Boolean = false,
    val keyboardVisible: Boolean = false,
    val toolbarVisible: Boolean = true,
    val performance: SessionPerformance = SessionPerformance(),
)

class SessionClient(
    val launch: SessionLaunch,
    private val auth: AuthClient,
    private val persistence: CookiePersistence,
    private val rememberMachinePassword: Boolean,
) : WebTechSocketListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var socket: WebTechSocket? = null
    private var userEnded = false
    private var conv = 0
    private var asyncConv = 0
    private val pending = mutableMapOf<Int, Continuation<JsonValue>>()
    private val asyncHandlers = mutableMapOf<String, (JsonValue) -> Unit>()
    private var setupComplete = false
    private var receivedMachineDetails = false
    private var terminalStarted = false
    private var autoSubmittedMachinePassword = false
    private var superKeyLatched = false
    private val performanceTracker = SessionPerformanceTracker()

    val framebuffer = Framebuffer()
    val terminal = ANSITerminal()

    private val _state = MutableStateFlow(
        SessionUiState(
            machineTitle = launch.title,
            osName = launch.osHint,
            rememberedMachinePassword = persistence.readMachinePassword(launch.targetID).orEmpty(),
        ),
    )
    val state: StateFlow<SessionUiState> = _state

    val osKind: RemoteOSKind
        get() = RemoteOSKind.detect(listOf(_state.value.osName, launch.osHint).joinToString(" "))

    val selectedDisplay: RemoteDisplay?
        get() {
            val displays = _state.value.displays
            val index = _state.value.selectedDisplayIndex
            return displays.getOrNull(index) ?: displays.firstOrNull()
        }

    fun connect() {
        disconnect()
        userEnded = false
        setupComplete = false
        receivedMachineDetails = false
        terminalStarted = false
        autoSubmittedMachinePassword = false
        superKeyLatched = false
        conv = 0
        asyncConv = 0
        asyncHandlers.clear()
        pending.clear()
        terminal.reset()
        performanceTracker.reset()
        _state.update {
            it.copy(
                status = "Connecting to ${launch.title}…",
                isTerminated = false,
                connectionFailed = false,
                layoutMode = SessionLayoutMode.DESKTOP,
                cadStatus = "",
                terminalBytesReceived = 0,
                performance = SessionPerformance(),
            )
        }
        val next = WebTechSocket(auth, this)
        socket = next
        next.connect()
    }

    fun disconnect() {
        socket?.close()
        socket = null
        val outstanding = pending.toMap()
        pending.clear()
        outstanding.values.forEach { it.resumeWithException(IllegalStateException("Session disconnected.")) }
    }

    fun submitMachinePassword(password: String, remember: Boolean) {
        _state.update { it.copy(needsMachinePassword = false) }
        if (remember && rememberMachinePassword && password.isNotEmpty()) {
            persistence.saveMachinePassword(launch.targetID, password)
            _state.update { it.copy(rememberedMachinePassword = password) }
        } else if (!remember) {
            persistence.deleteMachinePassword(launch.targetID)
            _state.update { it.copy(rememberedMachinePassword = "") }
        }
        sendSession(0, mapOf("password" to password))
    }

    fun selectDisplay(index: Int) {
        _state.update { it.copy(selectedDisplayIndex = index) }
        val display = selectedDisplay ?: return
        framebuffer.resize(display.logicalBounds.width, display.logicalBounds.height)
        publishFramebuffer()
        scope.launch {
            requestGrab()
            sendSession(1, SessionMessages.screenForceResendAll())
        }
    }

    fun setInputMode(mode: SessionInputMode) = _state.update { it.copy(inputMode = mode) }
    fun setZoomMode(mode: ZoomMode) = _state.update { it.copy(zoomMode = mode) }
    fun setKeyboardVisible(visible: Boolean) = _state.update { it.copy(keyboardVisible = visible) }
    fun setToolbarVisible(visible: Boolean) = _state.update { it.copy(toolbarVisible = visible) }
    fun setClipboardText(text: String) = _state.update { it.copy(clipboardText = text) }

    fun sendMouseMove(x: Int, y: Int) {
        val mapped = mappedMousePoint(x, y) ?: return
        noteRemoteInput()
        _state.update { it.copy(cursorX = mapped.localX.toFloat(), cursorY = mapped.localY.toFloat()) }
        sendSession(0, SessionMessages.mouseMove(mapped.remoteX, mapped.remoteY))
    }

    fun sendMouseButton(down: Boolean, button: Int, native: Int, x: Int, y: Int) {
        val mapped = mappedMousePoint(x, y) ?: return
        noteRemoteInput()
        _state.update {
            it.copy(
                cursorX = mapped.localX.toFloat(),
                cursorY = mapped.localY.toFloat(),
                clickRipple = if (!down) System.currentTimeMillis() else it.clickRipple,
            )
        }
        sendSession(0, SessionMessages.mouseButton(down, button, native, mapped.remoteX, mapped.remoteY))
    }

    fun sendWheel(amount: Int) {
        if (amount == 0) return
        noteRemoteInput()
        sendSession(0, SessionMessages.mouseWheel(amount))
    }

    fun sendMappedKey(vk: Int, pressed: Boolean, modifier: Int, andRelease: Boolean = false) {
        noteRemoteInput()
        sendSession(0, JavaKeyMapper.mappedKeyMessage(vk, pressed, modifier, andRelease))
    }

    fun sendUnicode(text: String, modifier: Int = 0) {
        noteRemoteInput()
        text.codePoints().forEach { codePoint ->
            sendSession(0, JavaKeyMapper.unicodeKeyMessage(codePoint, pressed = true, modifier = modifier, andRelease = true))
        }
    }

    fun rebootRemoteMachine() {
        _state.update { it.copy(rebootStatus = "Sending COMMAND_REBOOT…") }
        scope.launch {
            sendAsync(RemoteRestart.command()) { response ->
                if (ElevationAndRun.isError(response) || response["type"].int == SHMsg.error) {
                    _state.update {
                        it.copy(rebootStatus = "The server did not acknowledge COMMAND_REBOOT. Use the Terminal restart fallback.")
                    }
                } else {
                    _state.update { it.copy(rebootStatus = "Restart requested") }
                }
            }
            delay(2000)
            if (_state.value.rebootStatus == "Sending COMMAND_REBOOT…") {
                _state.update {
                    it.copy(rebootStatus = "No reboot acknowledgement from the WebTech bridge. Use the Terminal restart fallback.")
                }
            }
        }
    }

    fun sendTerminalRestartFallback() {
        openTerminal()
        sendTerminal(RemoteRestart.terminalCommand(osKind))
        _state.update { it.copy(rebootStatus = "Sent Terminal restart command") }
    }

    fun sendShortcut(item: ShortcutItem, latched: Set<ShortcutItem> = emptySet()) {
        if (item == ShortcutItem.CAD) {
            sendCAD()
            return
        }
        val modifier = buildModifier(latched)
        when (item) {
            ShortcutItem.ESCAPE -> tap(JavaKeyMapper.escape, modifier)
            ShortcutItem.TAB -> tap(JavaKeyMapper.tab, modifier)
            ShortcutItem.WIN -> tap(osKind.superKeyCode, modifier)
            ShortcutItem.CTRL -> tap(JavaKeyMapper.control, modifier)
            ShortcutItem.ALT -> tap(JavaKeyMapper.alt, modifier)
            ShortcutItem.ALT_TAB -> {
                sendMappedKey(JavaKeyMapper.alt, pressed = true, modifier = SHModifier.alt)
                tap(JavaKeyMapper.tab, SHModifier.alt)
                sendMappedKey(JavaKeyMapper.alt, pressed = false, modifier = 0)
            }
            ShortcutItem.TASK_MANAGER -> {
                sendMappedKey(JavaKeyMapper.control, pressed = true, modifier = SHModifier.ctrl)
                sendMappedKey(JavaKeyMapper.shift, pressed = true, modifier = SHModifier.ctrl or SHModifier.shift)
                tap(JavaKeyMapper.escape, SHModifier.ctrl or SHModifier.shift)
                sendMappedKey(JavaKeyMapper.shift, pressed = false, modifier = SHModifier.ctrl)
                sendMappedKey(JavaKeyMapper.control, pressed = false, modifier = 0)
            }
            ShortcutItem.WIN_R -> chord(osKind.superKeyCode, 'R')
            ShortcutItem.WIN_X -> chord(osKind.superKeyCode, 'X')
            ShortcutItem.COPY -> chordLetter('C', ShortcutChord.copyModifier(osKind))
            ShortcutItem.PASTE -> chordLetter('V', ShortcutChord.copyModifier(osKind))
            ShortcutItem.LEFT -> tap(JavaKeyMapper.left, modifier)
            ShortcutItem.UP -> tap(JavaKeyMapper.up, modifier)
            ShortcutItem.DOWN -> tap(JavaKeyMapper.down, modifier)
            ShortcutItem.RIGHT -> tap(JavaKeyMapper.right, modifier)
            else -> ShortcutItem.functionKey(item)?.let { tap(it, modifier) }
        }
    }

    private fun tap(vk: Int, modifier: Int) {
        sendMappedKey(vk, pressed = true, modifier = modifier)
        sendMappedKey(vk, pressed = false, modifier = modifier)
    }

    private fun chord(superVk: Int, letter: Char) {
        val modifier = if (osKind == RemoteOSKind.MAC) SHModifier.meta else SHModifier.meta
        sendMappedKey(superVk, pressed = true, modifier = modifier)
        chordLetter(letter, modifier)
        sendMappedKey(superVk, pressed = false, modifier = 0)
    }

    private fun chordLetter(letter: Char, modifier: Int) {
        val vk = ShortcutChord.letterVK(letter)
        if (vk != 0) tap(vk, modifier)
    }

    private fun buildModifier(latched: Set<ShortcutItem>): Int {
        var modifier = 0
        if (ShortcutItem.CTRL in latched) modifier = modifier or SHModifier.ctrl
        if (ShortcutItem.ALT in latched) modifier = modifier or SHModifier.alt
        if (ShortcutItem.WIN in latched) modifier = modifier or SHModifier.meta
        return modifier
    }

    fun sendCAD() {
        noteRemoteInput()
        _state.update { it.copy(cadStatus = "Requesting Ctrl+Alt+Del…") }
        scope.launch {
            sendAsync(ElevationAndRun.step1Command()) { response ->
                handleElevationAndRun(response)
            }
        }
    }

    fun tapSuperKey() {
        val vk = osKind.superKeyCode
        sendMappedKey(vk, pressed = true, modifier = 0, andRelease = true)
        superKeyLatched = false
    }

    fun openTerminal() {
        _state.update { it.copy(layoutMode = SessionLayoutMode.TERMINAL) }
        startTerminalIfNeeded()
    }

    fun openSplitTerminal() {
        _state.update { it.copy(layoutMode = SessionLayoutMode.SPLIT) }
        startTerminalIfNeeded()
    }

    fun showDesktop() {
        _state.update { it.copy(layoutMode = SessionLayoutMode.DESKTOP) }
    }

    fun restartTerminal() {
        terminalStarted = false
        terminal.reset()
        _state.update { it.copy(terminalBytesReceived = 0, terminalRevision = terminal.revision) }
        startTerminalIfNeeded()
    }

    fun sendClipboard(text: String, paste: Boolean) {
        sendSession(2, SessionMessages.clipPut(text, paste))
    }

    fun fetchClipboard() {
        sendSession(2, SessionMessages.clipGet())
    }

    fun runToolboxItem(toolID: String, name: String, onResult: (String) -> Unit = {}) {
        scope.launch {
            sendAsync(SessionMessages.runToolboxItem(toolID, name)) { response ->
                val detail = response["note"].string
                    ?: response["message"].string
                    ?: response["status"].string
                    ?: "Toolbox item sent (${response["type"].int ?: SHMsg.commandRunToolboxItem})"
                _state.update { it.copy(status = detail) }
                onResult(detail)
            }
            sendAsync(SessionMessages.toolboxItemStatus())
        }
    }

    fun sendTerminal(data: String) {
        startTerminalIfNeeded()
        if (!setupComplete || !terminalStarted) return
        sendSession(5, SessionMessages.terminalCommand(data))
    }

    fun resizeTerminal(rows: Int, cols: Int) {
        terminal.resize(rows, cols)
        _state.update { it.copy(terminalRevision = terminal.revision) }
        if (!setupComplete || !terminalStarted) return
        sendSession(5, SessionMessages.terminalWinSize(terminal.rows, terminal.cols))
    }

    fun startTerminalIfNeeded() {
        if (!setupComplete) return
        val shell = osKind.terminalShell
        if (!terminalStarted) {
            terminalStarted = true
            sendSession(5, SessionMessages.terminalNew(shell))
        }
        resizeTerminal(terminal.rows, terminal.cols)
    }

    fun endSession() {
        scope.launch {
            sendAsync(mapOf("type" to SHMsg.commandTerminateSession))
            delay(1000)
            userEnded = true
            disconnect()
            _state.update { it.copy(isTerminated = true, status = "Disconnected") }
        }
    }

    override fun onReady(user: JsonValue) {
        scope.launch {
            val parsed = TechUser.parse(user)
            currentUser = parsed
            _state.update { it.copy(status = "Connecting to ${launch.title}…") }
            connectToTarget()
        }
    }

    private var currentUser: TechUser? = null

    override fun onJSON(value: JsonValue) {
        scope.launch { handleJSON(value) }
    }

    override fun onBinary(data: ByteArray) {
        scope.launch { handleBinary(data) }
    }

    override fun onState(state: WebTechSocketState, detail: String) {
        scope.launch {
            _state.update { it.copy(status = detail) }
            if ((state == WebTechSocketState.CLOSED || state == WebTechSocketState.FAILED) && !userEnded) {
                _state.update { it.copy(connectionFailed = true, status = "Session connection failed: $detail") }
            }
        }
    }

    override fun onPasswordResetRequired() {
        scope.launch { _state.update { it.copy(status = "Password reset required") } }
    }

    private suspend fun connectToTarget() {
        val request = SessionMessages.connectRequest(launch.targetID)
        try {
            val response = transact(request)
            if (response["type"].int == SHPC.license) {
                _state.update {
                    it.copy(
                        connectionFailed = true,
                        status = response["note"].string ?: "License limit reached",
                    )
                }
            } else {
                _state.update { it.copy(status = "Waiting for remote desktop…") }
            }
        } catch (error: Exception) {
            _state.update { it.copy(connectionFailed = true, status = error.message ?: "Connect failed") }
        }
    }

    private suspend fun transact(request: Map<String, Any?>): JsonValue {
        val currentSocket = socket ?: throw IllegalStateException("Session socket is not connected.")
        val current = conv
        conv += 1
        return suspendCoroutine { continuation ->
            pending[current] = continuation
            val sent = currentSocket.sendJSON(PlaneMultiplexer.wrapTransaction(current, request))
            if (!sent) {
                pending.remove(current)
                continuation.resumeWithException(IllegalStateException("Unable to send session request."))
            }
        }
    }

    private fun handleJSON(value: JsonValue) {
        val envelope = PlaneMultiplexer.parseEnvelope(value) ?: return
        if (envelope.plane == SHPlane.techServer) {
            val transaction = PlaneMultiplexer.parsePlane0Response(envelope.payload) ?: return
            pending.remove(transaction.conv)?.resume(transaction.payload)
            return
        }
        if (envelope.plane == SHPlane.techNotify) {
            handleNotify(envelope.payload)
            return
        }
        if (envelope.plane == SHPlane.userConnect) {
            handlePlane2(envelope.payload)
        }
    }

    private fun handleNotify(payload: JsonValue) {
        when (payload["type"].int ?: 0) {
            SHPC.notifyRemoteUserAccept -> _state.update { it.copy(status = "Waiting for the remote user to accept") }
            SHPC.notifySGUpdating -> _state.update { it.copy(status = "Remote machine is updating") }
        }
    }

    private fun handlePlane2(payload: JsonValue) {
        if (!receivedMachineDetails) {
            receivedMachineDetails = true
            _state.update { it.copy(status = "Negotiating remote session…") }
            return
        }
        val nested = PlaneMultiplexer.parseNestedSession(payload) ?: return
        when (nested.plane) {
            0 -> handleSetupOrInput(nested.payload)
            1 -> handleScreen(nested.payload)
            2 -> handleClipboard(nested.payload)
            4 -> handleAsync(nested.payload)
            5 -> handleTerminal(nested.payload)
        }
    }

    private fun handleSetupOrInput(payload: JsonValue) {
        val type = payload["type"].int ?: 0
        if (setupComplete) return
        when (type) {
            SHMsg.socketFirst -> sendSession(0, mapOf("password" to ""))
            SHMsg.socketFirstMachinePassword, SHMsg.socketBadPassword -> {
                val bad = type == SHMsg.socketBadPassword
                if (bad) {
                    persistence.deleteMachinePassword(launch.targetID)
                    autoSubmittedMachinePassword = false
                    _state.update { it.copy(rememberedMachinePassword = "", machinePasswordError = true) }
                }
                val saved = persistence.readMachinePassword(launch.targetID)
                if (type == SHMsg.socketFirstMachinePassword && rememberMachinePassword && !autoSubmittedMachinePassword && !saved.isNullOrEmpty()) {
                    autoSubmittedMachinePassword = true
                    sendSession(0, mapOf("password" to saved))
                    return
                }
                _state.update {
                    it.copy(
                        needsMachinePassword = true,
                        machinePasswordError = bad,
                        rememberedMachinePassword = persistence.readMachinePassword(launch.targetID).orEmpty(),
                        status = "Machine password required",
                    )
                }
            }
            SHMsg.socketPasswordOK -> scope.launch { finishSetup() }
        }
    }

    private suspend fun finishSetup() {
        val user = currentUser ?: return
        sendSession(0, user.basicTechUser)
        setupComplete = true
        _state.update { it.copy(status = "Connected") }
        sendSession(1, SessionMessages.screenContinuous())
        releaseModifiers()
        startTerminalIfNeeded()
        sendAsync(mapOf("type" to SHMsg.commandGetMachineInfo)) { response ->
            val base = response["os"]["base_type"].string
            if (!base.isNullOrEmpty()) {
                _state.update { it.copy(osName = base) }
            }
        }
    }

    private fun handleScreen(payload: JsonValue) {
        when (payload["type"].int ?: 0) {
            SHMsg.screenSizePacket -> {
                val displays = DisplayGeometry.parse(payload)
                var index = _state.value.selectedDisplayIndex
                if (index >= displays.size) index = 0
                _state.update { it.copy(displays = displays, selectedDisplayIndex = index) }
                selectedDisplay?.let { display ->
                    framebuffer.resize(display.logicalBounds.width, display.logicalBounds.height)
                    publishFramebuffer()
                    scope.launch { requestGrab() }
                }
            }
            SHMsg.screenPacketAsPNG -> {
                drawJSONTile(payload)
                noteScreenFrame()
            }
            SHMsg.screenPacketBatch -> {
                payload["messages"].array.orEmpty().forEach { drawJSONTile(it) }
                noteScreenFrame()
            }
        }
    }

    private fun handleBinary(data: ByteArray) {
        try {
            val frame = SHWBDecoder.decode(data)
            val display = selectedDisplay ?: return
            frame.tiles.forEach { framebuffer.draw(it, display) }
            publishFramebuffer()
            noteScreenFrame()
        } catch (_: Exception) {
        }
    }

    private fun drawJSONTile(payload: JsonValue) {
        val display = selectedDisplay ?: return
        val x = payload["x"].int ?: 0
        val y = payload["y"].int ?: 0
        val img = payload["img"].string
        val png = if (!img.isNullOrEmpty()) android.util.Base64.decode(img, android.util.Base64.DEFAULT) else ByteArray(0)
        if (png.isEmpty()) return
        framebuffer.draw(ScreenTile(type = SHMsg.screenPacketAsPNG, x = x, y = y, pngData = png), display)
        publishFramebuffer()
    }

    private fun handleClipboard(payload: JsonValue) {
        if (payload["type"].int == SHMsg.clipGetState) {
            val text = payload["textContent"].string ?: return
            _state.update { it.copy(clipboardText = text) }
        }
    }

    private fun handleAsync(payload: JsonValue) {
        if (payload["type"].int == SHMsg.commandSessionInfo || payload["machineTitle"].string != null) {
            _state.update {
                it.copy(
                    machineTitle = payload["machineTitle"].string ?: it.machineTitle,
                    hostname = payload["hostname"].string ?: it.hostname,
                    osName = payload["osNameWithBitness"].string ?: it.osName,
                )
            }
        }
        if (payload["type"].int == SHMsg.waylandCaptureWarning) {
            _state.update { it.copy(status = "Wayland capture warning") }
        }
        val conv = payload["conv"].string ?: return
        val command = payload["command"]
        asyncHandlers.remove(conv)?.invoke(if (command.obj == null) payload else command)
    }

    private fun handleElevationAndRun(response: JsonValue) {
        val followUp = ElevationAndRun.followUpCommand(from = response)
        when {
            followUp != null -> {
                _state.update { it.copy(cadStatus = "Sending Ctrl+Alt+Del") }
                scope.launch {
                    sendAsync(followUp)
                    _state.update { it.copy(cadStatus = "Ctrl+Alt+Del sent") }
                }
            }
            ElevationAndRun.isElevationRequired(response) -> {
                _state.update { it.copy(cadStatus = "Elevation required", status = "Elevation required for Ctrl+Alt+Del") }
            }
            ElevationAndRun.isError(response) -> {
                _state.update { it.copy(cadStatus = "Ctrl+Alt+Del failed") }
            }
            else -> {
                _state.update { it.copy(cadStatus = "Ctrl+Alt+Del reply ${response["type"].int ?: 0}") }
            }
        }
    }

    private fun handleTerminal(payload: JsonValue) {
        if (payload["type"].int == SHMsg.terminalOutput) {
            val data = terminalOutputString(payload)
            if (data.isNotEmpty()) {
                terminal.feed(data)
                _state.update {
                    it.copy(
                        terminalBytesReceived = it.terminalBytesReceived + data.toByteArray().size,
                        terminalRevision = terminal.revision,
                    )
                }
            }
        }
    }

    private fun terminalOutputString(payload: JsonValue): String {
        payload["data"].string?.takeIf { it.isNotEmpty() }?.let { return it }
        payload["dataString"].string?.takeIf { it.isNotEmpty() }?.let { return it }
        val bytes = payload["data"].array ?: return ""
        val values = bytes.mapNotNull { it.int?.toByte() }.toByteArray()
        return values.toString(Charsets.UTF_8)
    }

    private suspend fun requestGrab() {
        val display = selectedDisplay ?: return
        sendSession(
            1,
            SessionMessages.screenGrab(
                display.logicalBounds.x,
                display.logicalBounds.y,
                display.logicalBounds.width,
                display.logicalBounds.height,
            ),
        )
    }

    private suspend fun sendAsync(command: Map<String, Any?>, handler: ((JsonValue) -> Unit)? = null) {
        val conv = asyncConv.toString()
        asyncConv += 1
        if (handler != null) asyncHandlers[conv] = handler
        sendSession(4, SessionMessages.asyncCommand(conv, command))
    }

    private fun sendSession(subplane: Int, payload: Map<String, Any?>) {
        socket?.sendJSON(PlaneMultiplexer.wrapSession(subplane, payload))
    }

    private fun releaseModifiers() {
        listOf(
            JavaKeyMapper.shift,
            JavaKeyMapper.control,
            JavaKeyMapper.alt,
            JavaKeyMapper.meta,
            JavaKeyMapper.windows,
        ).forEach { sendMappedKey(it, pressed = false, modifier = 0) }
    }

    private data class MappedPoint(val localX: Int, val localY: Int, val remoteX: Int, val remoteY: Int)

    private fun mappedMousePoint(x: Int, y: Int): MappedPoint? {
        val width = selectedDisplay?.logicalBounds?.width ?: framebuffer.width
        val height = selectedDisplay?.logicalBounds?.height ?: framebuffer.height
        if (width <= 1 || height <= 1) return null
        val local = MouseMapping.clampLocal(x, y, width, height)
        val originX = selectedDisplay?.logicalBounds?.x ?: 0
        val originY = selectedDisplay?.logicalBounds?.y ?: 0
        val remote = MouseMapping.absolute(local.first, local.second, originX, originY)
        return MappedPoint(local.first, local.second, remote.first, remote.second)
    }

    private fun publishFramebuffer() {
        _state.update { it.copy(framebufferGeneration = framebuffer.generation) }
    }

    private fun noteRemoteInput() {
        performanceTracker.noteInput()
        _state.update { it.copy(performance = performanceTracker.snapshot()) }
    }

    private fun noteScreenFrame() {
        val performance = performanceTracker.noteFrame()
        _state.update { it.copy(performance = performance) }
    }
}
