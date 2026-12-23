package com.heartpressed.simplehelptech.session

import com.heartpressed.simplehelptech.protocol.JavaKeyMapper
import com.heartpressed.simplehelptech.protocol.RemoteOSKind
import com.heartpressed.simplehelptech.protocol.SHModifier

enum class ShortcutItem(val id: String, val title: String) {
    ESCAPE("escape", "Esc"),
    TAB("tab", "Tab"),
    WIN("win", "Win"),
    CTRL("ctrl", "Ctrl"),
    ALT("alt", "Alt"),
    ALT_TAB("altTab", "Alt+Tab"),
    TASK_MANAGER("taskManager", "Ctrl+Shift+Esc"),
    WIN_R("winR", "Win+R"),
    WIN_X("winX", "Win+X"),
    COPY("copy", "Copy"),
    PASTE("paste", "Paste"),
    F1("f1", "F1"),
    F2("f2", "F2"),
    F3("f3", "F3"),
    F4("f4", "F4"),
    F5("f5", "F5"),
    F6("f6", "F6"),
    F7("f7", "F7"),
    F8("f8", "F8"),
    F9("f9", "F9"),
    F10("f10", "F10"),
    F11("f11", "F11"),
    F12("f12", "F12"),
    LEFT("left", "←"),
    UP("up", "↑"),
    DOWN("down", "↓"),
    RIGHT("right", "→"),
    CAD("cad", "CAD");

    val isModifier: Boolean
        get() = this == CTRL || this == ALT || this == WIN

    companion object {
        val defaultOrder: List<ShortcutItem> = entries.toList()

        fun fromId(id: String): ShortcutItem? = entries.firstOrNull { it.id == id }

        fun functionKey(item: ShortcutItem): Int? = when (item) {
            F1 -> 112
            F2 -> 113
            F3 -> 114
            F4 -> 115
            F5 -> 116
            F6 -> 117
            F7 -> 118
            F8 -> 119
            F9 -> 120
            F10 -> 121
            F11 -> 122
            F12 -> 123
            else -> null
        }
    }
}

data class ShortcutBarPreferences(
    val order: List<ShortcutItem>,
    val hidden: Set<ShortcutItem>,
    val collapsed: Boolean = false,
) {
    val visibleItems: List<ShortcutItem>
        get() = order.filter { it !in hidden }

    fun toggleHidden(item: ShortcutItem): ShortcutBarPreferences {
        val next = hidden.toMutableSet()
        if (!next.add(item)) next.remove(item)
        return copy(hidden = next)
    }

    fun move(from: Int, to: Int): ShortcutBarPreferences {
        if (from !in order.indices) return this
        val next = order.toMutableList()
        val item = next.removeAt(from)
        val insertion = if (to > from) to - 1 else to
        next.add(insertion.coerceIn(0, next.size), item)
        return copy(order = next)
    }

    fun normalize(): ShortcutBarPreferences {
        val seen = linkedSetOf<ShortcutItem>()
        val next = mutableListOf<ShortcutItem>()
        for (item in order) {
            if (seen.add(item)) next += item
        }
        for (item in ShortcutItem.defaultOrder) {
            if (seen.add(item)) next += item
        }
        return ShortcutBarPreferences(next, hidden.intersect(ShortcutItem.entries.toSet()), collapsed)
    }

    companion object {
        val default = ShortcutBarPreferences(ShortcutItem.defaultOrder, emptySet(), collapsed = false)
    }
}

object ShortcutBarStore {
    const val ORDER_KEY = "session.shortcutBar.order"
    const val HIDDEN_KEY = "session.shortcutBar.hidden"
    const val COLLAPSED_KEY = "session.shortcutBar.collapsed"

    fun load(store: BarPreferenceStore): ShortcutBarPreferences {
        var prefs = ShortcutBarPreferences.default
        store.getStringList(ORDER_KEY)?.let { raw ->
            prefs = prefs.copy(order = raw.mapNotNull(ShortcutItem::fromId))
        }
        store.getStringList(HIDDEN_KEY)?.let { raw ->
            prefs = prefs.copy(hidden = raw.mapNotNull(ShortcutItem::fromId).toSet())
        }
        if (store.contains(COLLAPSED_KEY)) {
            prefs = prefs.copy(collapsed = store.getStringList(COLLAPSED_KEY)?.firstOrNull() == "true")
        }
        return prefs.normalize()
    }

    fun save(prefs: ShortcutBarPreferences, store: BarPreferenceStore) {
        val normalized = prefs.normalize()
        store.putStringList(ORDER_KEY, normalized.order.map { it.id })
        store.putStringList(HIDDEN_KEY, normalized.hidden.map { it.id }.sorted())
        store.putStringList(COLLAPSED_KEY, listOf(normalized.collapsed.toString()))
    }
}

object ShortcutChord {
    fun copyModifier(os: RemoteOSKind): Int = if (os == RemoteOSKind.MAC) SHModifier.meta else SHModifier.ctrl

    fun letterVK(character: Char): Int = JavaKeyMapper.vk(forCharacter = character) ?: 0
}
