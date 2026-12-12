package com.kursbul.core.auth

import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertTrue
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test

class AppleAuthorizeTest {
    @Test
    fun sha256IsLowercaseHex() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", AppleAuthorize.sha256Hex("abc"))
    }

    @Test
    fun randomTokensAreLongDifferentAndFitTheStateRule() {
        val a = AppleAuthorize.randomToken()
        val b = AppleAuthorize.randomToken()
        assertTrue(a != b)
        assertTrue(a.length in 8..200)
        assertTrue(Regex("[A-Za-z0-9._~-]+").matches(a))
    }

    @Test
    fun authorizeUrlHasEverythingAppleNeedsAndOnlyTheNonceHash() {
        val url = AppleAuthorize.authorizeUrl("raw-nonce-1", "state-1").toHttpUrl()
        assertEquals("appleid.apple.com", url.host)
        assertEquals("/auth/authorize", url.encodedPath)
        assertEquals("com.kursbul.web", url.queryParameter("client_id"))
        assertEquals("https://api.kursbul.app/api/v1/auth/apple/android-callback", url.queryParameter("redirect_uri"))
        assertEquals("code id_token", url.queryParameter("response_type"))
        assertEquals("form_post", url.queryParameter("response_mode"))
        assertEquals("name email", url.queryParameter("scope"))
        assertEquals(AppleAuthorize.sha256Hex("raw-nonce-1"), url.queryParameter("nonce"))
        assertEquals("state-1", url.queryParameter("state"))
        assertFalse(url.toString().contains("raw-nonce-1"))
    }

    @Test
    fun returnWithHandoff() {
        val r = AppleAuthorize.parseReturn("https://kursbul.app/auth/apple/android?handoff=h-1&state=s-1")
        assertEquals(AppleReturn.Handoff("h-1", "s-1"), r)
        assertFalse(r.toString().contains("h-1"), "the handoff is never printed")
    }

    @Test
    fun returnWithErrors() {
        assertEquals(AppleReturn.Cancelled("s"), AppleAuthorize.parseReturn("https://kursbul.app/auth/apple/android?error=cancelled&state=s"))
        assertEquals(AppleReturn.Failed("s"), AppleAuthorize.parseReturn("https://kursbul.app/auth/apple/android?error=failed&state=s"))
        assertEquals(AppleReturn.Failed("s"), AppleAuthorize.parseReturn("https://kursbul.app/auth/apple/android?error=other&state=s"))
    }

    @Test
    fun anythingElseIsInvalid() {
        assertEquals(AppleReturn.Invalid, AppleAuthorize.parseReturn(null))
        assertEquals(AppleReturn.Invalid, AppleAuthorize.parseReturn("not a url"))
        assertEquals(AppleReturn.Invalid, AppleAuthorize.parseReturn("https://kursbul.app/auth/apple/android?handoff=h"))
        assertEquals(AppleReturn.Invalid, AppleAuthorize.parseReturn("https://kursbul.app/auth/apple/android?state=s"))
        assertEquals(AppleReturn.Invalid, AppleAuthorize.parseReturn("http://kursbul.app/auth/apple/android?handoff=h&state=s"))
        assertEquals(AppleReturn.Invalid, AppleAuthorize.parseReturn("https://evil.example/auth/apple/android?handoff=h&state=s"))
        assertEquals(AppleReturn.Invalid, AppleAuthorize.parseReturn("https://kursbul.app/other?handoff=h&state=s"))
    }
}
