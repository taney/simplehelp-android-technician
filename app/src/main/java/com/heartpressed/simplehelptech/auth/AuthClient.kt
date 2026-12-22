package com.heartpressed.simplehelptech.auth

import com.heartpressed.simplehelptech.protocol.JsonCodec
import com.heartpressed.simplehelptech.protocol.JsonValue
import com.heartpressed.simplehelptech.protocol.SHCookie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class AuthClient(
    private val serverURLProvider: () -> String,
    private val cookieJar: PersistentCookieJar,
    private val persistence: CookiePersistence,
    client: OkHttpClient? = null,
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    val http: OkHttpClient = client ?: OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val serverURL: String get() = CookiePersistence.normalizeServerURL(serverURLProvider())
    val host: String get() = CookiePersistence.hostOf(serverURL)

    fun restorePersistedCookies() {
        cookieJar.restore()
    }

    suspend fun status(): AuthStatus = withContext(Dispatchers.IO) {
        restorePersistedCookies()
        val json = get("/auth/v1/account/status")
        persistSession(null)
        AuthStatus(json["code"].int ?: 0)
    }

    suspend fun loginOptions(): List<LoginOption> = withContext(Dispatchers.IO) {
        val json = get("/auth/v1/account/login_options")
        (json.array ?: emptyList()).mapNotNull { item ->
            val name = item["name"].string ?: return@mapNotNull null
            LoginOption(name = name, type = item["type"].string ?: "oidc")
        }
    }

    suspend fun login(username: String, password: String): LoginResult = withContext(Dispatchers.IO) {
        restorePersistedCookies()
        val json = post("/auth/v1/account/login", AuthPayloads.login(username, password))
        val result = parseLogin(json)
        persistSession(result.sessionToken)
        result
    }

    suspend fun startMFA(): MFAChallenge = withContext(Dispatchers.IO) {
        val json = post("/auth/v1/account/mfa", AuthPayloads.mfaStart())
        persistSession(json["sessionToken"].string)
        parseMFA(json)
    }

    suspend fun submitMFA(code: String): LoginResult = withContext(Dispatchers.IO) {
        val json = post("/auth/v1/account/mfa", AuthPayloads.mfaSubmit(code))
        if (json["success"].bool == false) throw AuthError.InvalidMFA
        val result = parseLogin(json)
        persistSession(result.sessionToken ?: json["sessionToken"].string)
        result
    }

    suspend fun resetPassword(newPassword: String): LoginResult = withContext(Dispatchers.IO) {
        val json = post("/auth/v1/account/resetpwd", AuthPayloads.resetPassword(newPassword))
        if (json["success"].bool == false) throw AuthError.Unexpected("The new password was rejected.")
        val result = parseLogin(json)
        persistSession(result.sessionToken)
        result
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        try {
            post("/auth/v1/account/logout", AuthPayloads.logout())
        } catch (_: Exception) {
        }
        cookieJar.clearSessionCookieKeepTrusted()
    }

    fun currentSessionToken(): String? = currentSessionTokenWithSource().first

    fun currentSessionTokenWithSource(): Pair<String?, String> {
        cookieJar.restore()
        val cookie = cookieJar.currentSessionToken()
        if (!cookie.isNullOrEmpty()) return cookie to "cookie"
        val stored = persistence.readSessionToken(host)
        if (!stored.isNullOrEmpty()) return stored to "store"
        return null to "none"
    }

    fun readDeviceKey(): String? = persistence.readDeviceKey(host)

    fun saveDeviceKey(key: String) = persistence.saveDeviceKey(host, key)

    private fun persistSession(token: String?) {
        if (!token.isNullOrEmpty() && cookieJar.currentSessionToken().isNullOrEmpty()) {
            cookieJar.persistSessionTokenFallback(token, serverURL.startsWith("https://"))
        }
        persistence.saveCookies(host, cookieJar.snapshot())
        cookieJar.currentSessionToken()?.let { persistence.saveSessionToken(host, it) }
    }

    private fun parseLogin(json: JsonValue): LoginResult {
        val success = json["success"].bool ?: (
            json["sessionToken"].string != null ||
                json["passwordResetRequired"].bool == true ||
                json["emailMFARequired"].bool == true ||
                json["appMFARequired"].bool == true ||
                json["mfaSetupSecret"].string != null
            )
        return LoginResult(
            success = success,
            sessionToken = json["sessionToken"].string,
            passwordResetRequired = json["passwordResetRequired"].bool ?: false,
            minimumPasswordLength = json["minimumPasswordLength"].int ?: 1,
            mfaSetupSecret = json["mfaSetupSecret"].string,
            emailMFARequired = json["emailMFARequired"].bool ?: false,
            appMFARequired = json["appMFARequired"].bool ?: false,
        )
    }

    private fun parseMFA(json: JsonValue): MFAChallenge = MFAChallenge(
        type = json["type"].int ?: 0,
        emailAddress = json["emailAddress"].string,
        login = json["login"].string,
        hostname = json["hostname"].string,
        secret = json["secret"].string,
        codeLength = json["codeLength"].int,
        issuer = json["issuer"].string,
        sessionToken = json["sessionToken"].string,
        success = json["success"].bool,
    )

    private fun get(path: String): JsonValue = send(path, "GET", null)

    private fun post(path: String, body: Map<String, Any?>): JsonValue = send(path, "POST", body)

    private fun send(path: String, method: String, body: Map<String, Any?>?): JsonValue {
        val url = serverURL + path
        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("Connection", "close")
        if (method == "GET") {
            builder.get()
        } else {
            val encoded = JsonCodec.stringify(body ?: emptyMap<String, Any?>())
            builder.method(method, encoded.toRequestBody(jsonMedia))
        }
        http.newCall(builder.build()).execute().use { response ->
            if (response.code == 401) throw AuthError.Rejected
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) return JsonValue.parse("{}")
            return JsonCodec.parseOrNull(text) ?: JsonValue.parse("{}")
        }
    }
}
