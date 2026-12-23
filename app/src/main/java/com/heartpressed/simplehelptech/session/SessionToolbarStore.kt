package com.heartpressed.simplehelptech.session

enum class SessionToolbarItem(val id: String, val title: String) {
    INPUT_MODE("inputMode", "Trackpad / Touch"),
    KEYBOARD("keyboard", "Keyboard"),
    CAD("cad", "CAD"),
    FIT("fit", "Fit / Zoom"),
    DESKTOP("desktop", "Desktop"),
    TERMINAL("terminal", "Terminal"),
    SPLIT("split", "Split"),
    MONITORS("monitors", "Monitors"),
    CLIPBOARD("clipboard", "Clipboard"),
    MENU("menu", "Menu"),
    RESTART("restart", "Restart"),
    DISCONNECT("disconnect", "Disconnect");

    companion object {
        val defaultOrder: List<SessionToolbarItem> = entries.toList()

        fun fromId(id: String): SessionToolbarItem? = entries.firstOrNull { it.id == id }
    }
}

data class SessionToolbarPreferences(
    val order: List<SessionToolbarItem>,
    val hidden: Set<SessionToolbarItem>,
) {
    val visibleItems: List<SessionToolbarItem>
        get() = order.filter { it !in hidden }

    fun toggleHidden(item: SessionToolbarItem): SessionToolbarPreferences {
        val next = hidden.toMutableSet()
        if (!next.add(item)) next.remove(item)
        return copy(hidden = next)
    }

    fun move(from: Int, to: Int): SessionToolbarPreferences {
        if (from !in order.indices) return this
        val next = order.toMutableList()
        val item = next.removeAt(from)
        val insertion = if (to > from) to - 1 else to
        next.add(insertion.coerceIn(0, next.size), item)
        return copy(order = next)
    }

    fun normalize(): SessionToolbarPreferences {
        val seen = linkedSetOf<SessionToolbarItem>()
        val next = mutableListOf<SessionToolbarItem>()
        for (item in order) {
            if (seen.add(item)) next += item
        }
        for (item in SessionToolbarItem.defaultOrder) {
            if (seen.add(item)) next += item
        }
        return SessionToolbarPreferences(next, hidden.intersect(SessionToolbarItem.entries.toSet()))
    }

    companion object {
        val default = SessionToolbarPreferences(SessionToolbarItem.defaultOrder, emptySet())
    }
}

interface BarPreferenceStore {
    fun getStringList(key: String): List<String>?
    fun putStringList(key: String, value: List<String>)
    fun contains(key: String): Boolean
}

class MemoryBarPreferenceStore : BarPreferenceStore {
    private val values = mutableMapOf<String, List<String>>()
    override fun getStringList(key: String): List<String>? = values[key]
    override fun putStringList(key: String, value: List<String>) {
        values[key] = value
    }
    override fun contains(key: String): Boolean = values.containsKey(key)
}

object SessionToolbarStore {
    const val ORDER_KEY = "session.topToolbar.order"
    const val HIDDEN_KEY = "session.topToolbar.hidden"

    fun load(store: BarPreferenceStore): SessionToolbarPreferences {
        var prefs = SessionToolbarPreferences.default
        store.getStringList(ORDER_KEY)?.let { raw ->
            prefs = prefs.copy(order = raw.mapNotNull(SessionToolbarItem::fromId))
        }
        store.getStringList(HIDDEN_KEY)?.let { raw ->
            prefs = prefs.copy(hidden = raw.mapNotNull(SessionToolbarItem::fromId).toSet())
        }
        return prefs.normalize()
    }

    fun save(prefs: SessionToolbarPreferences, store: BarPreferenceStore) {
        val normalized = prefs.normalize()
        store.putStringList(ORDER_KEY, normalized.order.map { it.id })
        store.putStringList(HIDDEN_KEY, normalized.hidden.map { it.id }.sorted())
    }
}
