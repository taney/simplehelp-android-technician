package com.heartpressed.simplehelptech.protocol

data class MachineProperty(
    val key: String,
    val value: String,
)

object MachineNetworkInfo {
    val lanPropertyKeys: Set<String> = setOf(
        "lanip", "lan ip", "lan", "localip", "local ip", "internalip", "internal ip",
        "ipaddress", "ip address", "ipv4", "privateip", "private ip",
    )

    fun lanIPs(from: JsonValue): List<String> {
        val values = mutableListOf<String>()
        values += addresses(from["ipAddresses"])
        values += addresses(from["networkAdapters"])
        values += addresses(from["networkInterfaces"])
        values += addresses(from["ips"])
        values += addresses(from["lanIPs"])
        for (key in listOf("lanIP", "localIP", "internalIP", "lan", "privateIP")) {
            values += split(from[key].string.orEmpty())
        }
        val properties = from["properties"]
        properties.array?.let { items ->
            values += lanIPs(
                items.mapNotNull { item ->
                    val key = item["key"].string ?: item["name"].string ?: return@mapNotNull null
                    if (key.isBlank()) null else MachineProperty(key, item["value"].string.orEmpty())
                },
            )
        }
        properties.obj?.let { obj ->
            values += lanIPs(
                obj.keys.mapNotNull { key ->
                    val value = JsonValue(obj[key] ?: return@mapNotNull null).string ?: return@mapNotNull null
                    MachineProperty(key, value)
                },
            )
        }
        return unique(values)
    }

    fun lanIPs(fromProperties: List<MachineProperty>): List<String> {
        return unique(
            fromProperties.flatMap { property ->
                val key = property.key.trim().lowercase()
                if (key !in lanPropertyKeys) emptyList() else split(property.value)
            },
        )
    }

    fun merging(primary: List<String>, extra: List<String>): List<String> = unique(primary + extra)

    private fun addresses(value: JsonValue): List<String> {
        value.string?.let { return split(it) }
        val array = value.array ?: return emptyList()
        return array.flatMap { item ->
            item.string?.let { return@flatMap split(it) }
            val candidate = item["ip"].string
                ?: item["address"].string
                ?: item["lanIP"].string
                ?: item["localIP"].string
                ?: item["ipv4"].string
                ?: ""
            split(candidate)
        }
    }

    private fun split(raw: String): List<String> {
        return raw.split(',', ';', ' ', '\n')
            .map { it.trim() }
            .filter { isUsableLANAddress(it) }
    }

    private fun isUsableLANAddress(value: String): Boolean {
        if (value.isEmpty()) return false
        val lowered = value.lowercase()
        return lowered != "127.0.0.1" && lowered != "::1" && lowered != "localhost"
    }

    private fun unique(values: List<String>): List<String> {
        val seen = linkedSetOf<String>()
        return values.filter { seen.add(it.lowercase()) }
    }
}
