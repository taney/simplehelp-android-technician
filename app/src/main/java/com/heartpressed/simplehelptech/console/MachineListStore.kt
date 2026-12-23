package com.heartpressed.simplehelptech.console

import com.heartpressed.simplehelptech.protocol.JsonCodec
import com.heartpressed.simplehelptech.protocol.JsonValue
import com.heartpressed.simplehelptech.protocol.RemoteMachine
import java.io.File

data class MachineRowProjection(
    val machineID: String,
    val displayName: String,
    val groupPath: String,
    val isOnline: Boolean,
    val osIconKey: String,
    val subtitle: String,
) {
    companion object {
        fun from(machine: RemoteMachine): MachineRowProjection = MachineRowProjection(
            machineID = machine.machineID,
            displayName = machine.displayName,
            groupPath = machine.groupPath,
            isOnline = machine.online,
            osIconKey = osIconKey(machine.os),
            subtitle = subtitle(machine),
        )

        fun osIconKey(os: String): String {
            val value = os.lowercase()
            return when {
                value.contains("win") -> "pc"
                value.contains("mac") || value.contains("os x") -> "laptop"
                value.contains("linux") -> "terminal"
                else -> "desktop"
            }
        }

        fun subtitle(machine: RemoteMachine): String {
            val parts = buildList {
                if (machine.os.isNotBlank()) add(machine.os)
                if (machine.consoleUser.isNotBlank()) add(machine.consoleUser)
                if (machine.sessionCount > 0) add("In session")
            }
            return if (parts.isEmpty()) machine.hostname else parts.joinToString(" · ")
        }
    }
}

class MachineListStore {
    private val live = linkedMapOf<String, RemoteMachine>()
    var published: List<RemoteMachine> = emptyList()
        private set
    var publishedProjection: List<MachineRowProjection> = emptyList()
        private set
    var scrolling: Boolean = false
        private set
    var pendingVisibleFlush: Boolean = false
        private set
    var lastFlushAt: Long? = null
        private set
    var lastFallbackReloadAt: Long? = null
        private set
    var uiFlushCount: Int = 0
        private set

    val liveCount: Int get() = live.size

    val liveMachines: List<RemoteMachine>
        get() = sorted(live.values.toList())

    fun liveMachine(id: String): RemoteMachine? = live[id]

    fun replaceAll(machines: List<RemoteMachine>) {
        live.clear()
        machines.forEach { live[it.machineID] = it }
        pendingVisibleFlush = true
    }

    fun ingest(machine: RemoteMachine) {
        live[machine.machineID] = machine
        pendingVisibleFlush = true
    }

    fun remove(id: String) {
        live.remove(id)
        pendingVisibleFlush = true
    }

    fun setScrolling(active: Boolean) {
        scrolling = active
    }

    fun flushVisible(now: Long = System.currentTimeMillis(), force: Boolean = false): Boolean {
        if (scrolling && !force) {
            pendingVisibleFlush = true
            return false
        }
        val last = lastFlushAt
        if (!force && last != null && now - last < FLUSH_INTERVAL_MS) {
            pendingVisibleFlush = true
            return false
        }
        val next = liveMachines
        val projection = next.map(MachineRowProjection::from)
        lastFlushAt = now
        pendingVisibleFlush = false
        if (projection == publishedProjection) {
            published = next
            return false
        }
        published = next
        publishedProjection = projection
        uiFlushCount += 1
        return true
    }

    fun flushAfterScroll(now: Long = System.currentTimeMillis()): Boolean {
        if (scrolling || !pendingVisibleFlush) return false
        return flushVisible(now = now, force = true)
    }

    fun shouldReloadFromNotification(now: Long = System.currentTimeMillis()): Boolean {
        val last = lastFallbackReloadAt ?: return true
        return now - last >= RELOAD_DEBOUNCE_MS
    }

    fun noteFallbackReload(now: Long = System.currentTimeMillis()) {
        lastFallbackReloadAt = now
    }

    companion object {
        const val FLUSH_INTERVAL_MS = 3_000L
        const val RELOAD_DEBOUNCE_MS = 2_500L

        fun sorted(machines: List<RemoteMachine>): List<RemoteMachine> {
            return machines.sortedWith(
                compareBy<RemoteMachine, String>(String.CASE_INSENSITIVE_ORDER) { it.displayName }
                    .thenBy { it.machineID },
            )
        }
    }
}

object MachineListCache {
    fun fileFor(serverURL: String, directory: File): File {
        val key = serverURL
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .replace("/", "_")
        val safe = buildString {
            key.forEach { ch ->
                if (ch.isLetterOrDigit()) append(ch) else append('_')
            }
        }.ifBlank { "server" }
        return File(directory, "$safe.json")
    }

    fun save(machines: List<RemoteMachine>, serverURL: String, directory: File) {
        directory.mkdirs()
        val payload = MachineListStore.sorted(machines).map { it.toCacheMap() }
        fileFor(serverURL, directory).writeText(JsonCodec.stringify(payload))
    }

    fun load(serverURL: String, directory: File): List<RemoteMachine> {
        val file = fileFor(serverURL, directory)
        if (!file.exists()) return emptyList()
        val parsed = com.heartpressed.simplehelptech.protocol.JsonCodec.parseOrNull(file.readText()) ?: return emptyList()
        val machines = parsed.array.orEmpty().mapNotNull(RemoteMachine::parse)
        return MachineListStore.sorted(machines)
    }
}
