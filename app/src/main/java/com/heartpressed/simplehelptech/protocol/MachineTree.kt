package com.heartpressed.simplehelptech.protocol

data class RemoteMachine(
    val machineID: String,
    val name: String,
    val online: Boolean,
    val sessionCount: Int = 0,
    val os: String = "",
    val consoleUser: String = "",
    val groups: List<String> = emptyList(),
    val hostname: String = "",
    val wanIP: String = "",
    val lanIPs: List<String> = emptyList(),
    val disks: List<DiskVolume> = emptyList(),
) {
    val inSession: Boolean get() = sessionCount > 0

    val displayName: String
        get() = name.ifBlank { hostname.ifBlank { machineID } }

    val groupPath: String
        get() = if (groups.isEmpty()) "Ungrouped" else groups.joinToString(" / ")

    val lanIPDisplay: String
        get() = lanIPs.joinToString(", ")

    fun toCacheMap(): Map<String, Any?> = linkedMapOf(
        "machineID" to machineID,
        "name" to name,
        "online" to online,
        "sessionCount" to sessionCount,
        "os" to os,
        "consoleUser" to consoleUser,
        "groups" to groups,
        "hostname" to hostname,
        "wanIP" to wanIP,
        "lanIPs" to lanIPs,
        "ipAddresses" to lanIPs,
        "disks" to disks.map { volume ->
            linkedMapOf(
                "name" to volume.name,
                "totalBytes" to volume.totalBytes,
                "usedBytes" to volume.usedBytes,
                "freeBytes" to volume.freeBytes,
                "usedPercentage" to volume.usedPercent,
            )
        },
    )

    companion object {
        fun parse(value: JsonValue): RemoteMachine? {
            val id = value["machineID"].string ?: return null
            val groups = value["groups"].array?.mapNotNull { it.string } ?: emptyList()
            return RemoteMachine(
                machineID = id,
                name = value["name"].string ?: id,
                online = value["online"].bool ?: false,
                sessionCount = value["sessionCount"].int ?: 0,
                os = value["os"].string ?: "",
                consoleUser = value["consoleUser"].string ?: "",
                groups = groups,
                hostname = value["hostname"].string ?: "",
                wanIP = value["wanIP"].string ?: value["wan"].string ?: "",
                lanIPs = MachineNetworkInfo.lanIPs(from = value),
                disks = MachineDiskInfo.volumes(from = value),
            )
        }
    }
}

data class MachineFolder(
    val name: String,
    val path: String,
    val children: List<MachineFolder>,
    val machines: List<RemoteMachine>,
) {
    val totalCount: Int
        get() = machines.size + children.sumOf { it.totalCount }

    val onlineCount: Int
        get() = machines.count { it.online } + children.sumOf { it.onlineCount }
}

object MachineTree {
    fun groupPath(groups: List<String>): List<String> {
        val parts = ArrayList<String>()
        for (group in groups) {
            group.split('/')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { parts.add(it) }
        }
        return parts
    }

    fun groupPath(machine: RemoteMachine): List<String> = groupPath(machine.groups)

    fun build(
        machines: List<RemoteMachine>,
        query: String = "",
        onlineOnly: Boolean = false,
    ): MachineFolder {
        val needle = query.trim().lowercase()
        val filtered = machines.filter { machine ->
            if (onlineOnly && !machine.online) return@filter false
            if (needle.isEmpty()) return@filter true
            val haystack = buildString {
                append(machine.name).append(' ')
                append(machine.hostname).append(' ')
                append(machine.os).append(' ')
                append(machine.consoleUser).append(' ')
                append(machine.machineID).append(' ')
                append(machine.wanIP).append(' ')
                append(machine.lanIPDisplay).append(' ')
                append(groupPath(machine).joinToString(" / "))
            }.lowercase()
            haystack.contains(needle)
        }

        data class MutableFolder(
            val name: String,
            val path: String,
            val children: LinkedHashMap<String, MutableFolder> = linkedMapOf(),
            val machines: MutableList<RemoteMachine> = mutableListOf(),
        )

        val root = MutableFolder(name = "", path = "")
        for (machine in filtered.sortedBy { it.name.lowercase() }) {
            var cursor = root
            val pathParts = groupPath(machine)
            var built = ""
            for (part in pathParts) {
                built = if (built.isEmpty()) part else "$built / $part"
                cursor = cursor.children.getOrPut(part) { MutableFolder(name = part, path = built) }
            }
            cursor.machines.add(machine)
        }

        fun freeze(folder: MutableFolder): MachineFolder = MachineFolder(
            name = folder.name,
            path = folder.path,
            children = folder.children.values.map(::freeze).sortedBy { it.name.lowercase() },
            machines = folder.machines.toList(),
        )

        return freeze(root)
    }
}
