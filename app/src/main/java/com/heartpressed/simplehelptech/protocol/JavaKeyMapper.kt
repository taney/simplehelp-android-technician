package com.heartpressed.simplehelptech.protocol

enum class RemoteOSKind {
    WINDOWS,
    MAC,
    LINUX,
    OTHER;

    val superKeyCode: Int
        get() = when (this) {
            MAC -> JavaKeyMapper.meta
            else -> JavaKeyMapper.windows
        }

    val superKeyLabel: String
        get() = when (this) {
            MAC -> "Cmd"
            WINDOWS -> "Win"
            else -> "Super"
        }

    val terminalShell: Int
        get() = if (this == WINDOWS) 1 else 3

    companion object {
        fun detect(osName: String): RemoteOSKind {
            val value = osName.lowercase()
            return when {
                value.contains("win") -> WINDOWS
                value.contains("mac") || value.contains("os x") || value.contains("darwin") -> MAC
                value.contains("linux") || value.contains("ubuntu") || value.contains("debian") ||
                    value.contains("centos") || value.contains("fedora") || value.contains("rhel") -> LINUX
                else -> OTHER
            }
        }
    }
}

object JavaKeyMapper {
    const val enter = 10
    const val backspace = 8
    const val tab = 9
    const val shift = 16
    const val control = 17
    const val alt = 18
    const val escape = 27
    const val space = 32
    const val pageUp = 33
    const val pageDown = 34
    const val end = 35
    const val home = 36
    const val left = 37
    const val up = 38
    const val right = 39
    const val down = 40
    const val delete = 127
    const val meta = 157
    const val windows = 524

    fun vk(forSpecial: String): Int? {
        when (forSpecial) {
            "Enter", "Return" -> return enter
            "Backspace" -> return backspace
            "Tab" -> return tab
            "Shift" -> return shift
            "Control", "Ctrl" -> return control
            "Alt" -> return alt
            "Escape", "Esc" -> return escape
            " " -> return space
            "PageUp" -> return pageUp
            "PageDown" -> return pageDown
            "End" -> return end
            "Home" -> return home
            "ArrowLeft", "Left" -> return left
            "ArrowUp", "Up" -> return up
            "ArrowRight", "Right" -> return right
            "ArrowDown", "Down" -> return down
            "Delete" -> return delete
            "Meta", "Cmd", "Command" -> return meta
            "Win", "Windows" -> return windows
        }
        if (forSpecial.startsWith("F")) {
            val number = forSpecial.drop(1).toIntOrNull()
            if (number != null && number in 1..24) {
                return if (number <= 12) 111 + number else 61440 + (number - 13)
            }
        }
        return null
    }

    fun superKeyCode(osName: String): Int = RemoteOSKind.detect(osName).superKeyCode

    fun superKeyLabel(osName: String): String = RemoteOSKind.detect(osName).superKeyLabel

    fun vk(forCharacter: Char): Int? {
        val value = forCharacter.code
        if (value in 48..57) return value
        if (value in 65..90) return value
        if (value in 97..122) return value - 32
        return when (forCharacter) {
            ',' -> 44
            '-' -> 45
            '.' -> 46
            '/' -> 47
            ';' -> 59
            '=' -> 61
            '[' -> 91
            '\\' -> 92
            ']' -> 93
            '`' -> 192
            '\'' -> 222
            else -> null
        }
    }

    fun mappedKeyMessage(
        javaKeycode: Int,
        pressed: Boolean,
        modifier: Int,
        andRelease: Boolean = false,
    ): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.key,
        "modifier" to modifier,
        "keyPressed" to pressed,
        "andRelease" to andRelease,
        "preferMappedMode" to false,
        "javaKeycode" to javaKeycode,
        "nativeKeycode" to -1,
        "characterTyped" to SHMsg.charUndefined,
    )

    fun unicodeKeyMessage(
        codePoint: Int,
        pressed: Boolean,
        modifier: Int = 0,
        andRelease: Boolean = false,
    ): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.key,
        "modifier" to modifier,
        "keyPressed" to pressed,
        "andRelease" to andRelease,
        "preferMappedMode" to true,
        "javaKeycode" to SHMsg.vkUndefined,
        "nativeKeycode" to -1,
        "characterTyped" to codePoint,
    )
}
