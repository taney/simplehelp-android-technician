package com.heartpressed.simplehelptech.console

import com.heartpressed.simplehelptech.auth.AuthClient
import com.heartpressed.simplehelptech.net.WebTechSocket
import com.heartpressed.simplehelptech.net.WebTechSocketListener
import com.heartpressed.simplehelptech.net.WebTechSocketState
import com.heartpressed.simplehelptech.protocol.JsonValue
import com.heartpressed.simplehelptech.protocol.PlaneMultiplexer
import com.heartpressed.simplehelptech.protocol.RemoteMachine
import com.heartpressed.simplehelptech.protocol.SHMsg
import com.heartpressed.simplehelptech.protocol.SHPC
import com.heartpressed.simplehelptech.protocol.SHPlane
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

class ConsoleClient(
    private val auth: AuthClient,
    private val cacheDirectory: File,
    private val serverURLProvider: () -> String,
) : WebTechSocketListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private var socket: WebTechSocket? = null
    private var conv = 0
    private val pending = mutableMapOf<Int, Continuation<JsonValue>>()
    private var reconnectJob: Job? = null
    private var flushJob: Job? = null
    private var reloadJob: Job? = null
    private var userClosed = false
    private var reconnectAttempt = 0
    private val store = MachineListStore()

    private val _state = MutableStateFlow(ConsoleUiState())
    val state: StateFlow<ConsoleUiState> = _state

    init {
        restoreCachedMachines()
    }

    fun setQuery(query: String) = _state.update { it.copy(query = query) }
    fun setOnlineOnly(onlineOnly: Boolean) = _state.update { it.copy(onlineOnly = onlineOnly) }
    fun setTab(tab: Int) = _state.update { it.copy(selectedTab = tab) }

    fun liveMachine(id: String): RemoteMachine? = store.liveMachine(id)

    fun setMachineListScrolling(scrolling: Boolean) {
        store.setScrolling(scrolling)
        if (!scrolling && store.flushAfterScroll()) {
            publishVisibleMachines()
        }
    }

    fun refreshNow() {
        scope.launch { reloadMachines(force = true) }
    }

    fun connect() {
        userClosed = false
        reconnectJob?.cancel()
        restoreCachedMachines()
        openSocket()
    }

    fun disconnect() {
        userClosed = true
        reconnectJob?.cancel()
        flushJob?.cancel()
        reloadJob?.cancel()
        flushJob = null
        reloadJob = null
        closeSocket(keepLists = false)
        _state.update {
            it.copy(isReady = false, isReconnecting = false, connectionDetail = "Disconnected")
        }
    }

    fun retry() {
        userClosed = false
        _state.update { it.copy(isReconnecting = true, lastError = null, connectionDetail = "Retrying console connection") }
        openSocket()
    }

    private fun openSocket() {
        closeSocket(keepLists = true)
        conv = 0
        val next = WebTechSocket(auth, this)
        socket = next
        next.connect()
    }

    private fun closeSocket(keepLists: Boolean) {
        socket?.close()
        socket = null
        val outstanding = pending.toMap()
        pending.clear()
        outstanding.values.forEach { it.resumeWithException(IllegalStateException("Console disconnected.")) }
        if (!keepLists) {
            store.replaceAll(emptyList())
            store.flushVisible(force = true)
            _state.update { it.copy(machines = emptyList(), customers = emptyList(), sessions = emptyList(), user = null) }
        }
    }

    suspend fun refreshAll() {
        if (!_state.value.isReady) return
        reloadMachines(force = true)
        reloadQueue()
        reloadSessions()
    }

    suspend fun reloadMachines(force: Boolean = true) {
        if (_state.value.user?.canViewMachineList == false) return
        if (!force) {
            scheduleFallbackReload()
            return
        }
        _state.update { it.copy(isRefreshingMachines = true) }
        try {
            val payload = transact(mapOf("type" to SHMsg.getMachineList))
            val machines = payload["machines"].array.orEmpty().mapNotNull(RemoteMachine::parse)
            store.replaceAll(machines)
            store.noteFallbackReload()
            store.flushVisible(force = true)
            persistPublishedMachines()
            _state.update {
                it.copy(
                    machines = store.published,
                    connectionDetail = "Loaded ${store.liveCount} machines",
                    isRefreshingMachines = false,
                )
            }
            startFlushLoop()
        } catch (error: Exception) {
            _state.update { it.copy(lastError = error.message, isRefreshingMachines = false) }
        }
    }

    suspend fun reloadQueue() {
        if (_state.value.user?.canRemoteSupport == false) return
        try {
            val payload = transact(mapOf("type" to SHMsg.getCustomerList))
            val customers = payload["customers"].array.orEmpty().mapNotNull(SupportCustomer::parse)
            _state.update { it.copy(customers = customers) }
        } catch (_: Exception) {
        }
    }

    suspend fun reloadSessions() {
        if (_state.value.user?.canRemoteSupport == false) return
        try {
            val payload = transact(mapOf("type" to SHMsg.getCustomerSessionsList))
            val sessions = payload["sessions"].array.orEmpty().mapNotNull(SupportSessionInfo::parse)
            _state.update { it.copy(sessions = sessions) }
        } catch (_: Exception) {
        }
    }

    suspend fun endSupportSession(sessionID: String) {
        try {
            transact(mapOf("type" to SHMsg.kill, "id" to sessionID))
            reloadSessions()
        } catch (_: Exception) {
        }
    }

    private suspend fun transact(request: Map<String, Any?>): JsonValue {
        val currentSocket = socket ?: throw IllegalStateException("Console socket is not connected.")
        val current = mutex.withLock {
            val value = conv
            conv += 1
            value
        }
        return suspendCoroutine { continuation ->
            pending[current] = continuation
            val sent = currentSocket.sendJSON(PlaneMultiplexer.wrapTransaction(current, request))
            if (!sent) {
                pending.remove(current)
                continuation.resumeWithException(IllegalStateException("Unable to send console request."))
            }
        }
    }

    override fun onReady(user: JsonValue) {
        scope.launch {
            _state.update {
                it.copy(
                    user = TechUser.parse(user),
                    isReady = true,
                    isReconnecting = false,
                    lastError = null,
                    connectionDetail = if (it.machines.isEmpty()) "Loading machines" else it.connectionDetail,
                )
            }
            reconnectAttempt = 0
            refreshAll()
        }
    }

    override fun onJSON(value: JsonValue) {
        scope.launch { handleJSON(value) }
    }

    override fun onBinary(data: ByteArray) = Unit

    override fun onState(state: WebTechSocketState, detail: String) {
        scope.launch {
            _state.update { it.copy(connectionDetail = detail) }
            if (state == WebTechSocketState.CLOSED || state == WebTechSocketState.FAILED) {
                _state.update { it.copy(isReady = false, lastError = detail) }
                scheduleReconnect()
            }
        }
    }

    override fun onPasswordResetRequired() {
        scope.launch {
            _state.update { it.copy(connectionDetail = "Password reset required") }
        }
    }

    private fun scheduleReconnect() {
        if (userClosed) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            _state.update {
                it.copy(
                    isReconnecting = true,
                    connectionDetail = if (it.machines.isEmpty()) "Reconnecting console" else "Reconnecting · ${it.machines.size} machines",
                )
            }
            val delayMs = (1000L * (1 shl reconnectAttempt.coerceAtMost(4))).coerceAtMost(15000L)
            reconnectAttempt++
            delay(delayMs)
            if (!userClosed) openSocket()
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
            handleNotification(envelope.payload)
        }
    }

    private fun handleNotification(payload: JsonValue) {
        val type = payload["type"].int ?: 0
        if (type == SHPC.notifyBatch) {
            payload["messages"].array.orEmpty().forEach { handleNotification(it) }
            return
        }
        when (type) {
            SHPC.notifyListChanged -> scope.launch { reloadQueue() }
            SHPC.notifyCustomerLiveChanged -> scope.launch { reloadSessions() }
            SHPC.notifyMachineAdded, SHPC.notifyMachineOnline, SHPC.notifyMachineOffline,
            SHPC.notifyMachineDataChanged, SHPC.notifyMachineFilterableChanged,
            -> {
                val machine = RemoteMachine.parse(payload["machine"])
                if (machine != null) {
                    store.ingest(machine)
                    startFlushLoop()
                } else {
                    scheduleFallbackReload()
                }
            }
            SHPC.notifyMachineRemoved -> {
                val machine = RemoteMachine.parse(payload["machine"])
                if (machine != null) {
                    store.remove(machine.machineID)
                    startFlushLoop()
                }
            }
            SHPC.notifyMachineRemovedByID -> {
                val machineID = payload["machine"].string
                if (machineID != null) {
                    store.remove(machineID)
                    startFlushLoop()
                }
            }
        }
    }

    private fun restoreCachedMachines() {
        val cached = MachineListCache.load(serverURLProvider(), cacheDirectory)
        if (cached.isEmpty()) return
        store.replaceAll(cached)
        store.flushVisible(force = true)
        _state.update {
            it.copy(
                machines = store.published,
                connectionDetail = "Showing ${cached.size} cached machines",
            )
        }
    }

    private fun persistPublishedMachines() {
        MachineListCache.save(store.liveMachines, serverURLProvider(), cacheDirectory)
    }

    private fun publishVisibleMachines() {
        persistPublishedMachines()
        _state.update { it.copy(machines = store.published) }
    }

    private fun startFlushLoop() {
        if (flushJob?.isActive == true) return
        flushJob = scope.launch {
            while (true) {
                delay(MachineListStore.FLUSH_INTERVAL_MS)
                publishScheduledFlush()
            }
        }
    }

    private fun publishScheduledFlush() {
        if (store.scrolling) {
            store.flushVisible(force = false)
            return
        }
        if (store.flushVisible(force = true)) {
            publishVisibleMachines()
        } else {
            persistPublishedMachines()
        }
    }

    private fun scheduleFallbackReload() {
        if (reloadJob?.isActive == true) return
        val delayMs = if (store.shouldReloadFromNotification()) 0L else MachineListStore.RELOAD_DEBOUNCE_MS
        reloadJob = scope.launch {
            if (delayMs > 0) delay(delayMs)
            reloadJob = null
            reloadMachines(force = true)
        }
    }
}
