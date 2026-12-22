package com.heartpressed.simplehelptech.protocol

object SessionMessages {
    fun mouseMove(x: Int, y: Int): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.mouseMove,
        "point" to linkedMapOf("x" to x, "y" to y),
    )

    fun mouseButton(down: Boolean, button: Int, native: Int, x: Int, y: Int): Map<String, Any?> = linkedMapOf(
        "type" to if (down) SHMsg.mouseDown else SHMsg.mouseUp,
        "point" to linkedMapOf("x" to x, "y" to y),
        "button" to button,
        "nativebutton" to native,
    )

    fun mouseWheel(amount: Int): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.mouseWheel,
        "amount" to amount,
    )

    fun screenContinuous(): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.screenContinuous,
        "continuousSend" to true,
    )

    fun screenGrab(x: Int, y: Int, width: Int, height: Int): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.screenGrab,
        "grabArea" to linkedMapOf(
            "x" to x,
            "y" to y,
            "width" to width,
            "height" to height,
        ),
        "enc" to 3,
        "fil" to 53,
        "comp" to 100,
        "coldepth" to 256,
        "suggested_delay" to 0,
    )

    fun screenForceResendAll(): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.screenForceResendAll,
    )

    fun asyncCommand(conv: String, command: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.asyncCommand,
        "conv" to conv,
        "command" to command,
    )

    fun terminalNew(shell: Int, terminalNumber: Int = 0): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.terminalNew,
        "terminalNumber" to terminalNumber,
        "shell" to shell,
    )

    fun terminalCommand(data: String, terminalNumber: Int = 0): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.terminalCommand,
        "terminalNumber" to terminalNumber,
        "dataString" to data,
    )

    fun terminalWinSize(rows: Int, cols: Int, terminalNumber: Int = 0): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.terminalWinSize,
        "terminalNumber" to terminalNumber,
        "rows" to rows,
        "cols" to cols,
    )

    fun clipPut(text: String, paste: Boolean): Map<String, Any?> = linkedMapOf(
        "type" to if (paste) SHMsg.clipPutStateAndPaste else SHMsg.clipPutState,
        "textContent" to text,
    )

    fun clipGet(): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.clipGetState,
    )

    fun runToolboxItem(toolID: String, name: String): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.commandRunToolboxItem,
        "toolID" to toolID,
        "name" to name,
        "toolboxItem" to name,
        "itemName" to name,
    )

    fun toolboxItemStatus(): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.commandRunToolboxItemStatus,
    )

    fun connectRequest(targetID: String): Map<String, Any?> {
        return if (targetID.startsWith("SG_")) {
            linkedMapOf("type" to SHMsg.connectToMachine, "machineID" to targetID)
        } else {
            linkedMapOf("type" to SHMsg.connectTo, "connectToID" to targetID)
        }
    }
}

object ElevationAndRun {
    fun step1Command(): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.requestElevationAndRun,
        "command" to linkedMapOf("type" to SHMsg.commandDoControlAltDelete),
    )

    fun followUpCommand(): Map<String, Any?> = linkedMapOf(
        "type" to SHMsg.commandDoControlAltDelete,
    )

    fun isError(response: JsonValue): Boolean {
        val type = response["type"].int ?: return false
        return type == SHMsg.error
    }

    fun isElevationRequired(response: JsonValue): Boolean {
        val type = response["type"].int ?: return false
        return type == SHMsg.errorElevationRequired
    }

    fun followUpCommand(from: JsonValue): Map<String, Any?>? {
        if (isElevationRequired(from) || isError(from)) return null
        val nestedType = from["command"]["type"].int
        if (nestedType != null) {
            return from["command"].toMap().ifEmpty { followUpCommand() }
        }
        return followUpCommand()
    }

    fun step1Frame(conv: String): Map<String, Any?> =
        PlaneMultiplexer.wrapSession(4, SessionMessages.asyncCommand(conv, step1Command()))

    fun step2Frame(conv: String): Map<String, Any?> =
        PlaneMultiplexer.wrapSession(4, SessionMessages.asyncCommand(conv, followUpCommand()))
}

object MouseMapping {
    fun clampLocal(x: Int, y: Int, width: Int, height: Int): Pair<Int, Int> {
        val maxX = (width - 1).coerceAtLeast(0)
        val maxY = (height - 1).coerceAtLeast(0)
        return x.coerceIn(0, maxX) to y.coerceIn(0, maxY)
    }

    fun absolute(localX: Int, localY: Int, originX: Int, originY: Int): Pair<Int, Int> {
        return (localX + originX) to (localY + originY)
    }
}
