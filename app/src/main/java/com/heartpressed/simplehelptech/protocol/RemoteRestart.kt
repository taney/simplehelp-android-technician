package com.heartpressed.simplehelptech.protocol

object RemoteRestart {
    const val commandType = SHMsg.commandReboot

    fun command(): Map<String, Any?> = linkedMapOf("type" to commandType)

    fun terminalCommand(os: RemoteOSKind): String = when (os) {
        RemoteOSKind.WINDOWS -> "shutdown /r /t 0\r"
        RemoteOSKind.MAC -> "sudo shutdown -r now\n"
        RemoteOSKind.LINUX, RemoteOSKind.OTHER -> "sudo reboot\n"
    }

    fun confirmationMessage(machineName: String): String =
        "Restart $machineName? This sends COMMAND_REBOOT to the remote machine and will disconnect the session."
}
