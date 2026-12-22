package com.heartpressed.simplehelptech.protocol

data class PlaneEnvelope(
    val plane: Int,
    val payload: JsonValue,
)

data class Plane0Transaction(
    val conv: Int,
    val payload: JsonValue,
)

data class NestedSession(
    val plane: Int,
    val payload: JsonValue,
)

object PlaneMultiplexer {
    const val rememberedDeviceOS = "Android (WebTech)"

    fun handshakePayload(sessionToken: String?): Map<String, Any?> = linkedMapOf(
        "credentials" to linkedMapOf(
            "username" to null,
            "password" to null,
            "sessionToken64" to sessionToken,
        ),
    )

    fun rememberedDeviceReply(key: String?): Map<String, Any?> = linkedMapOf(
        "key" to key,
        "os" to rememberedDeviceOS,
    )

    fun wrapTransaction(conv: Int, request: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        "plane" to SHPlane.techServer,
        "payload" to linkedMapOf(
            "type" to SHMsg.mtWrap,
            "conv" to conv,
            "payload" to request,
        ),
    )

    fun wrapSession(subplane: Int, payload: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        "plane" to SHPlane.userConnect,
        "payload" to linkedMapOf(
            "plane" to subplane,
            "payload" to payload,
        ),
    )

    fun parseEnvelope(value: JsonValue): PlaneEnvelope? {
        val plane = value["plane"].int ?: return null
        return PlaneEnvelope(plane = plane, payload = value["payload"])
    }

    fun parsePlane0Response(payload: JsonValue): Plane0Transaction? {
        val conv = payload["conv"].int ?: return null
        val inner = payload["payload"]
        return Plane0Transaction(conv = conv, payload = if (inner.isNull) payload else inner)
    }

    fun parseNestedSession(payload: JsonValue): NestedSession? {
        val plane = payload["plane"].int ?: return null
        return NestedSession(plane = plane, payload = payload["payload"])
    }
}
