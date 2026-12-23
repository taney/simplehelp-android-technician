package com.heartpressed.simplehelptech.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

object JsonCodec {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = true
    }

    fun parse(text: String): JsonValue = JsonValue(json.parseToJsonElement(text))

    fun parseOrNull(text: String): JsonValue? = try {
        parse(text)
    } catch (_: Exception) {
        null
    }

    fun stringify(value: Any?): String = encode(value).toString()

    fun encode(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is JsonValue -> value.element
        is Boolean -> JsonPrimitive(value)
        is Int -> JsonPrimitive(value)
        is Long -> JsonPrimitive(value)
        is Float -> JsonPrimitive(value)
        is Double -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value.toDouble())
        is String -> JsonPrimitive(value)
        is Map<*, *> -> buildJsonObject {
            value.forEach { (k, v) ->
                if (k != null) put(k.toString(), encode(v))
            }
        }
        is Iterable<*> -> buildJsonArray { value.forEach { add(encode(it)) } }
        is Array<*> -> buildJsonArray { value.forEach { add(encode(it)) } }
        else -> JsonPrimitive(value.toString())
    }

    fun obj(vararg pairs: Pair<String, Any?>): JsonObject = buildJsonObject {
        pairs.forEach { (k, v) -> put(k, encode(v)) }
    }
}

class JsonValue(val element: JsonElement) {
    val isNull: Boolean get() = element is JsonNull
    val obj: JsonObject? get() = element as? JsonObject
    val array: List<JsonValue>?
        get() = (element as? JsonArray)?.map { JsonValue(it) }

    val string: String?
        get() = (element as? JsonPrimitive)?.contentOrNull

    val int: Int?
        get() {
            val primitive = element as? JsonPrimitive ?: return null
            primitive.intOrNull?.let { return it }
            primitive.longOrNull?.let { return it.toInt() }
            primitive.doubleOrNull?.let { return it.toInt() }
            return primitive.contentOrNull?.toIntOrNull()
        }

    val long: Long?
        get() {
            val primitive = element as? JsonPrimitive ?: return null
            primitive.longOrNull?.let { return it }
            primitive.doubleOrNull?.let { return it.toLong() }
            return primitive.contentOrNull?.toLongOrNull()
        }

    val bool: Boolean?
        get() {
            val primitive = element as? JsonPrimitive ?: return null
            primitive.booleanOrNull?.let { return it }
            return when (primitive.contentOrNull?.lowercase()) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
        }

    operator fun get(key: String): JsonValue {
        val obj = element as? JsonObject ?: return JsonValue(JsonNull)
        return JsonValue(obj[key] ?: JsonNull)
    }

    fun toMap(): Map<String, Any?> {
        val obj = element as? JsonObject ?: return emptyMap()
        return obj.mapValues { (_, v) -> JsonValue(v).toAny() }
    }

    fun toAny(): Any? = when (val el = element) {
        is JsonNull -> null
        is JsonPrimitive -> when {
            el.isString -> el.content
            el.booleanOrNull != null -> el.booleanOrNull
            el.intOrNull != null -> el.intOrNull
            el.longOrNull != null -> el.longOrNull
            el.doubleOrNull != null -> el.doubleOrNull
            else -> el.content
        }
        is JsonObject -> el.mapValues { JsonValue(it.value).toAny() }
        is JsonArray -> el.map { JsonValue(it).toAny() }
    }

    override fun toString(): String = element.toString()

    companion object {
        val NULL = JsonValue(JsonNull)
        fun parse(text: String): JsonValue = JsonCodec.parse(text)
    }
}

fun jsonObjectOf(vararg pairs: Pair<String, Any?>): Map<String, Any?> = linkedMapOf(*pairs)
