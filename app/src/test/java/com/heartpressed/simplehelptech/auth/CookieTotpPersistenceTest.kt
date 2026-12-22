package com.heartpressed.simplehelptech.auth

import com.heartpressed.simplehelptech.protocol.SHCookie
import com.heartpressed.simplehelptech.protocol.SHPC
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieTotpPersistenceTest {
    @Test
    fun persistsAllCookiesAndRestoresThemBeforeStatusCheck() {
        val store = MemoryKeyValueStore()
        val persistence = CookiePersistence(store)
        val host = "hpconnect.me"
        persistence.saveCookies(
            host,
            listOf(
                StoredCookie(SHCookie.sessionName, "session-abc", host, hostOnly = true, secure = true),
                StoredCookie("shelp-trusted-device", "trusted-xyz", host, hostOnly = true, secure = true),
                StoredCookie("other", "1", host, hostOnly = true),
            ),
        )
        persistence.saveDeviceKey(host, "device-token-171")

        val restored = persistence.restoreForStatus(host)
        assertEquals(3, restored.size)
        assertTrue(restored.any { it.name == SHCookie.sessionName && it.value == "session-abc" })
        assertTrue(restored.any { it.name == "shelp-trusted-device" && it.value == "trusted-xyz" })
        assertEquals("device-token-171", persistence.readDeviceKey(host))
        assertEquals("session-abc", persistence.readSessionToken(host))
    }

    @Test
    fun trustedDeviceSkipsLoginWhenStatusCodeIsOne() {
        assertTrue(CookiePersistence.shouldSkipLogin(1))
        assertFalse(CookiePersistence.shouldSkipLogin(0))
        assertFalse(CookiePersistence.shouldSkipLogin(2))
        assertEquals(171, SHPC.totpTokenSet)
        assertEquals(170, SHPC.totpTokenRequest)
    }

    @Test
    fun logoutClearsSessionCookieButKeepsTrustedDeviceCookiesAndTotpToken() {
        val store = MemoryKeyValueStore()
        val persistence = CookiePersistence(store)
        val host = "hpconnect.me"
        persistence.saveCookies(
            host,
            listOf(
                StoredCookie(SHCookie.sessionName, "session-abc", host, hostOnly = true),
                StoredCookie("shelp-trusted-device", "trusted-xyz", host, hostOnly = true),
            ),
        )
        persistence.saveDeviceKey(host, "device-token-171")
        persistence.clearSessionCookie(host)

        val remaining = persistence.loadCookies(host)
        assertTrue(remaining.none { it.name == SHCookie.sessionName })
        assertTrue(remaining.any { it.name == "shelp-trusted-device" })
        assertEquals("device-token-171", persistence.readDeviceKey(host))
        assertNull(persistence.readSessionToken(host))
    }

    @Test
    fun cookieJarRoundTripPreservesTrustedCookiesAcrossLogins() {
        val store = MemoryKeyValueStore()
        val persistence = CookiePersistence(store)
        val jar = PersistentCookieJar(persistence) { "hpconnect.me" }
        persistence.saveCookies(
            "hpconnect.me",
            listOf(StoredCookie("shelp-trusted-device", "trusted-xyz", "hpconnect.me", hostOnly = true, secure = true)),
        )
        jar.restore()
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("hpconnect.me").build()
        val loaded = jar.loadForRequest(url)
        assertTrue(loaded.any { it.name == "shelp-trusted-device" && it.value == "trusted-xyz" })
    }
}
