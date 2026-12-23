package com.heartpressed.simplehelptech.protocol

data class DiskVolume(
    val name: String,
    val totalBytes: Long? = null,
    val usedBytes: Long? = null,
    val freeBytes: Long? = null,
    val usedPercent: Double? = null,
) {
    val resolvedUsedPercent: Double?
        get() {
            usedPercent?.let { return it.coerceIn(0.0, 100.0) }
            val total = totalBytes ?: return null
            if (total <= 0L) return null
            usedBytes?.let { return (it.toDouble() / total.toDouble() * 100.0).coerceIn(0.0, 100.0) }
            freeBytes?.let { return ((total - it).toDouble() / total.toDouble() * 100.0).coerceIn(0.0, 100.0) }
            return null
        }

    val summary: String
        get() {
            val total = totalBytes?.let(MachineDiskInfo::formatBytes)
            val free = freeBytes?.let(MachineDiskInfo::formatBytes)
            val used = usedBytes?.let(MachineDiskInfo::formatBytes)
            if (free != null && total != null) return "$free / $total free"
            val percent = resolvedUsedPercent
            if (used != null && total != null && percent != null) {
                return "$used / $total · ${kotlin.math.round(percent).toInt()}%"
            }
            if (percent != null) return "${kotlin.math.round(percent).toInt()}% used"
            if (total != null) return total
            return "—"
        }
}

object MachineDiskInfo {
    fun volumes(from: JsonValue): List<DiskVolume> {
        val collected = mutableListOf<DiskVolume>()
        collected += parseList(from["disks"])
        collected += parseList(from["volumes"])
        collected += parseList(from["drives"])
        collected += parseList(from["storage"])
        if (collected.isEmpty()) {
            parseVolume(from, "Disk")?.let { single ->
                if (single.totalBytes != null || single.usedPercent != null || single.freeBytes != null) {
                    collected += single
                }
            }
        }
        val properties = from["properties"]
        properties.array?.let { items ->
            collected += volumes(
                items.mapNotNull { item ->
                    val key = item["key"].string ?: item["name"].string ?: return@mapNotNull null
                    if (key.isBlank()) null else MachineProperty(key, item["value"].string.orEmpty())
                },
            )
        }
        properties.obj?.let { obj ->
            collected += volumes(
                obj.keys.mapNotNull { key ->
                    val value = JsonValue(obj[key] ?: return@mapNotNull null).string ?: return@mapNotNull null
                    MachineProperty(key, value)
                },
            )
        }
        return unique(collected)
    }

    fun volumes(fromProperties: List<MachineProperty>): List<DiskVolume> {
        var total: Long? = null
        var used: Long? = null
        var free: Long? = null
        var percent: Double? = null
        val named = mutableListOf<DiskVolume>()
        for (property in fromProperties) {
            val key = property.key.trim().lowercase()
            val namedVolume = namedVolume(property)
            if (namedVolume != null) {
                named += namedVolume
            } else when (key) {
                "disk size", "disksize", "total disk", "totaldisk", "storage", "capacity" ->
                    total = parseBytes(property.value) ?: total
                "disk used", "diskused", "used space", "usedspace" ->
                    used = parseBytes(property.value) ?: used
                "disk free", "diskfree", "free space", "freespace", "free" ->
                    free = parseBytes(property.value) ?: free
                "disk usage", "diskusage", "used percentage", "usedpercentage", "disk percent" ->
                    percent = parsePercent(property.value) ?: percent
            }
        }
        if (total != null || used != null || free != null || percent != null) {
            named.add(0, DiskVolume("Disk", total, used, free, percent))
        }
        return unique(named)
    }

    fun merging(primary: List<DiskVolume>, extra: List<DiskVolume>): List<DiskVolume> = unique(primary + extra)

    fun formatBytes(bytes: Long): String {
        val value = bytes.toDouble()
        val tb = 1_099_511_627_776.0
        val gb = 1_073_741_824.0
        val mb = 1_048_576.0
        return when {
            value >= tb -> String.format("%.1f TB", value / tb)
            value >= gb -> String.format("%.0f GB", value / gb)
            value >= mb -> String.format("%.0f MB", value / mb)
            else -> "$bytes B"
        }
    }

    fun parseBytes(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val lowered = trimmed.lowercase().replace(",", "")
        val match = Regex("""^([0-9]*\.?[0-9]+)\s*(.*)$""").matchEntire(lowered)
        if (match == null) return trimmed.toLongOrNull()
        val number = match.groupValues[1].toDoubleOrNull() ?: return trimmed.toLongOrNull()
        val unit = match.groupValues[2].trim()
        if (unit.isEmpty()) {
            return if (number >= 10_000_000) number.toLong() else (number * 1_073_741_824.0).toLong()
        }
        val multiplier = when (unit) {
            "b", "byte", "bytes" -> 1.0
            "k", "kb", "kib" -> 1024.0
            "m", "mb", "mib" -> 1_048_576.0
            "g", "gb", "gib" -> 1_073_741_824.0
            "t", "tb", "tib" -> 1_099_511_627_776.0
            else -> 1.0
        }
        return (number * multiplier).toLong()
    }

    fun parsePercent(raw: String): Double? = raw.trim().replace("%", "").toDoubleOrNull()

    private fun parseList(value: JsonValue): List<DiskVolume> {
        return value.array.orEmpty().mapIndexedNotNull { index, item ->
            parseVolume(item, "Volume ${index + 1}")
        }
    }

    private fun parseVolume(json: JsonValue, fallbackName: String): DiskVolume? {
        if (json.obj == null) return null
        val name = json["name"].string
            ?: json["volume"].string
            ?: json["drive"].string
            ?: json["mount"].string
            ?: fallbackName
        val total = bytes(json, listOf("total", "totalBytes", "size", "capacity", "diskSize", "totalSpace"))
        val used = bytes(json, listOf("used", "usedBytes", "usedSpace"))
        val free = bytes(json, listOf("free", "freeBytes", "freeSpace", "available"))
        val percent = percent(json, listOf("usedPercentage", "usedPercent", "percentUsed", "usage"))
        if (total == null && used == null && free == null && percent == null) return null
        var resolvedFree = free
        var resolvedUsed = used
        if (resolvedFree == null && total != null && used != null) resolvedFree = (total - used).coerceAtLeast(0)
        if (resolvedUsed == null && total != null && free != null) resolvedUsed = (total - free).coerceAtLeast(0)
        return DiskVolume(name, total, resolvedUsed, resolvedFree, percent)
    }

    private fun namedVolume(property: MachineProperty): DiskVolume? {
        val key = property.key.lowercase()
        if (!key.contains("disk") && !key.contains("volume") && !key.contains("drive")) return null
        if (key in setOf("disk size", "disk used", "disk free", "disk usage")) return null
        val parts = property.value.split("/").map { it.trim() }
        if (parts.size == 2) {
            val used = parseBytes(parts[0])
            val total = parseBytes(parts[1])
            if (used != null && total != null) {
                return DiskVolume(property.key, total, used, (total - used).coerceAtLeast(0), null)
            }
        }
        if (property.value.contains("%")) {
            parsePercent(property.value)?.let {
                return DiskVolume(property.key, usedPercent = it)
            }
        }
        return null
    }

    private fun bytes(json: JsonValue, keys: List<String>): Long? {
        for (key in keys) {
            json[key].long?.let { return it }
            (json[key].toAny() as? Number)?.let { return it.toLong() }
            json[key].string?.let { parseBytes(it) }?.let { return it }
        }
        return null
    }

    private fun percent(json: JsonValue, keys: List<String>): Double? {
        for (key in keys) {
            (json[key].toAny() as? Number)?.let { return it.toDouble() }
            json[key].string?.let { parsePercent(it) }?.let { return it }
        }
        return null
    }

    private fun unique(volumes: List<DiskVolume>): List<DiskVolume> {
        val seen = linkedSetOf<String>()
        return volumes.filter { seen.add(it.name.lowercase()) }
    }
}
