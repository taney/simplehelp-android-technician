package com.heartpressed.simplehelptech.auth

import com.heartpressed.simplehelptech.protocol.JsonCodec
import com.heartpressed.simplehelptech.protocol.JsonValue
import com.heartpressed.simplehelptech.protocol.SHCookie
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAt: Long = Long.MAX_VALUE,
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
    val hostOnly: Boolean = false,
    val persistent: Boolean = true,
) {
    fun toOkHttp(): Cookie {
        val builder = Cookie.Builder()
            .name(name)
            .value(value)
            .path(path.ifBlank { "/" })
        if (hostOnly) builder.hostOnlyDomain(domain) else builder.domain(domain)
        if (persistent && expiresAt < Long.MAX_VALUE) builder.expiresAt(expiresAt)
        if (secure) builder.secure()
        if (httpOnly) builder.httpOnly()
        return builder.build()
    }

    companion object {
        fun fromOkHttp(cookie: Cookie): StoredCookie = StoredCookie(
            name = cookie.name,
            value = cookie.value,
            domain = cookie.domain,
            path = cookie.path,
            expiresAt = cookie.expiresAt,
            secure = cookie.secure,
            httpOnly = cookie.httpOnly,
            hostOnly = cookie.hostOnly,
            persistent = cookie.persistent,
        )
    }
}

interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

class MemoryKeyValueStore : KeyValueStore {
    private val map = linkedMapOf<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String) {
        map[key] = value
    }
    override fun remove(key: String) {
        map.remove(key)
    }
}

class CookiePersistence(private val store: KeyValueStore) {
    fun saveCookies(host: String, cookies: List<StoredCookie>) {
        val array = buildJsonArray {
            cookies.forEach { cookie ->
                add(
                    buildJsonObject {
                        put("name", cookie.name)
                        put("value", cookie.value)
                        put("domain", cookie.domain)
                        put("path", cookie.path)
                        put("expiresAt", cookie.expiresAt)
                        put("secure", cookie.secure)
                        put("httpOnly", cookie.httpOnly)
                        put("hostOnly", cookie.hostOnly)
                        put("persistent", cookie.persistent)
                    },
                )
            }
        }
        store.put(cookiesKey(host), array.toString())
        cookies.firstOrNull { it.name == SHCookie.sessionName && it.value.isNotEmpty() }?.let {
            store.put(sessionTokenKey(host), it.value)
        }
    }

    fun loadCookies(host: String): List<StoredCookie> {
        val raw = store.get(cookiesKey(host)) ?: return emptyList()
        val parsed = JsonValue.parse(raw)
        val array = parsed.element as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val item = JsonValue(element)
            val name = item["name"].string ?: return@mapNotNull null
            val value = item["value"].string ?: return@mapNotNull null
            StoredCookie(
                name = name,
                value = value,
                domain = item["domain"].string ?: host,
                path = item["path"].string ?: "/",
                expiresAt = item["expiresAt"].element.toString().toLongOrNull()
                    ?: item["expiresAt"].int?.toLong()
                    ?: Long.MAX_VALUE,
                secure = item["secure"].bool ?: false,
                httpOnly = item["httpOnly"].bool ?: false,
                hostOnly = item["hostOnly"].bool ?: false,
                persistent = item["persistent"].bool ?: true,
            )
        }
    }

    fun saveSessionToken(host: String, token: String) {
        store.put(sessionTokenKey(host), token)
    }

    fun readSessionToken(host: String): String? = store.get(sessionTokenKey(host))?.takeIf { it.isNotEmpty() }

    fun saveDeviceKey(host: String, key: String) {
        store.put(deviceKey(host), key)
    }

    fun readDeviceKey(host: String): String? = store.get(deviceKey(host))?.takeIf { it.isNotEmpty() }

    fun saveMachinePassword(machineID: String, password: String) {
        store.put("machinePassword:$machineID", password)
    }

    fun readMachinePassword(machineID: String): String? =
        store.get("machinePassword:$machineID")?.takeIf { it.isNotEmpty() }

    fun deleteMachinePassword(machineID: String) {
        store.remove("machinePassword:$machineID")
    }

    fun persistTokenCookie(host: String, token: String, secure: Boolean) {
        val existing = loadCookies(host).filterNot { it.name == SHCookie.sessionName }.toMutableList()
        existing.add(
            StoredCookie(
                name = SHCookie.sessionName,
                value = token,
                domain = host,
                path = "/",
                secure = secure,
                hostOnly = true,
            ),
        )
        saveCookies(host, existing)
        saveSessionToken(host, token)
    }

    fun clearSessionCookie(host: String) {
        val remaining = loadCookies(host).filterNot { it.name == SHCookie.sessionName }
        saveCookies(host, remaining)
        store.remove(sessionTokenKey(host))
    }

    fun restoreForStatus(host: String): List<StoredCookie> = loadCookies(host)

    companion object {
        fun cookiesKey(host: String) = "cookies:$host"
        fun sessionTokenKey(host: String) = "sessionToken:$host"
        fun deviceKey(host: String) = "totpDevice:$host"

        fun hostOf(serverURL: String): String {
            val normalized = normalizeServerURL(serverURL)
            return normalized.toHttpUrlOrNull()?.host ?: normalized
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore(':')
        }

        fun normalizeServerURL(raw: String): String {
            var value = raw.trim()
            if (value.isEmpty()) return "https://hpconnect.me"
            if (!value.startsWith("http://") && !value.startsWith("https://")) {
                value = "https://$value"
            }
            return value.trimEnd('/')
        }

        fun websocketURL(serverURL: String): String {
            val http = normalizeServerURL(serverURL).toHttpUrlOrNull()
                ?: return "wss://hpconnect.me/"
            val scheme = if (http.isHttps) "wss" else "ws"
            val port = if ((http.isHttps && http.port == 443) || (!http.isHttps && http.port == 80)) {
                ""
            } else {
                ":${http.port}"
            }
            return "$scheme://${http.host}$port/"
        }

        fun shouldSkipLogin(statusCode: Int): Boolean = statusCode == 1

        fun mergeCookies(existing: List<StoredCookie>, incoming: List<StoredCookie>): List<StoredCookie> {
            val map = linkedMapOf<String, StoredCookie>()
            fun key(cookie: StoredCookie) = "${cookie.name}|${cookie.domain}|${cookie.path}"
            existing.forEach { map[key(it)] = it }
            incoming.forEach { map[key(it)] = it }
            val now = System.currentTimeMillis()
            return map.values.filter { !it.persistent || it.expiresAt > now }
        }
    }
}

class PersistentCookieJar(
    private val persistence: CookiePersistence,
    private val hostProvider: () -> String,
) : okhttp3.CookieJar {
    private val memory = mutableListOf<StoredCookie>()
    private var restoredHost: String? = null

    @Synchronized
    fun restore() {
        val host = hostProvider()
        memory.clear()
        memory.addAll(persistence.restoreForStatus(host))
        restoredHost = host
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        ensureRestored()
        val incoming = cookies.map { StoredCookie.fromOkHttp(it) }
        val merged = CookiePersistence.mergeCookies(memory, incoming)
        memory.clear()
        memory.addAll(merged)
        persistence.saveCookies(hostProvider(), memory.toList())
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        ensureRestored()
        val now = System.currentTimeMillis()
        return memory.mapNotNull { stored ->
            try {
                val cookie = stored.toOkHttp()
                if (cookie.expiresAt <= now) null
                else if (cookie.matches(url)) cookie
                else null
            } catch (_: Exception) {
                null
            }
        }
    }

    @Synchronized
    fun snapshot(): List<StoredCookie> {
        ensureRestored()
        return memory.toList()
    }

    @Synchronized
    fun currentSessionToken(): String? {
        ensureRestored()
        return memory.firstOrNull { it.name == SHCookie.sessionName }?.value
            ?: persistence.readSessionToken(hostProvider())
    }

    @Synchronized
    fun persistSessionTokenFallback(token: String, secure: Boolean) {
        ensureRestored()
        if (currentSessionToken().isNullOrEmpty()) {
            persistence.persistTokenCookie(hostProvider(), token, secure)
            restore()
        } else {
            persistence.saveCookies(hostProvider(), memory.toList())
        }
    }

    @Synchronized
    fun clearSessionCookieKeepTrusted() {
        ensureRestored()
        memory.removeAll { it.name == SHCookie.sessionName }
        persistence.clearSessionCookie(hostProvider())
        persistence.saveCookies(hostProvider(), memory.toList())
    }

    @Synchronized
    private fun ensureRestored() {
        if (restoredHost != hostProvider()) {
            restore()
        }
    }
}
