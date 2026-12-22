package com.heartpressed.simplehelptech.protocol

data class LogicalBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

data class RemoteDisplay(
    val logicalBounds: LogicalBounds,
    val physicalWidth: Int,
    val physicalHeight: Int,
) {
    val scaleFactor: Double
        get() {
            val logical = logicalBounds.width
            if (logical <= 0) return 1.0
            val physical = if (physicalWidth > 0) physicalWidth else logical
            return physical.toDouble() / logical.toDouble()
        }
}

object DisplayGeometry {
    fun parse(payload: JsonValue): List<RemoteDisplay> {
        val dimensions = payload["dimensions"].array ?: return emptyList()
        return dimensions.mapNotNull { item ->
            val logical = item["logicalBounds"]
            val width = logical["width"].int ?: return@mapNotNull null
            val height = logical["height"].int ?: return@mapNotNull null
            val physical = item["physicalSize"]
            RemoteDisplay(
                logicalBounds = LogicalBounds(
                    x = logical["x"].int ?: 0,
                    y = logical["y"].int ?: 0,
                    width = width,
                    height = height,
                ),
                physicalWidth = physical["width"].int ?: width,
                physicalHeight = physical["height"].int ?: height,
            )
        }
    }
}
