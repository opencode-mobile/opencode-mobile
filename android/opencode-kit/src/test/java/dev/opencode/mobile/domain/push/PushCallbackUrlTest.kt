package dev.opencode.mobile.domain.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushCallbackUrlTest {
    private val origin = "https://relay.example.com"

    @Test
    fun acceptsANotifyUrlOnTheRelayOrigin() {
        assertTrue(PushCallbackUrl.isValid("$origin/v2/notify/AQabc-_123", origin))
        assertTrue(PushCallbackUrl.isValid("$origin/v2/notify/" + "a".repeat(1024), origin))
    }

    @Test
    fun refusesOtherOriginsSchemesAndPorts() {
        assertFalse(PushCallbackUrl.isValid("https://evil.example.com/v2/notify/abc", origin))
        assertFalse(PushCallbackUrl.isValid("http://relay.example.com/v2/notify/abc", origin))
        assertFalse(PushCallbackUrl.isValid("https://relay.example.com:8443/v2/notify/abc", origin))
        assertFalse(PushCallbackUrl.isValid("https://relay.example.com.evil.example/v2/notify/abc", origin))
        assertFalse(PushCallbackUrl.isValid("https://RELAY.example.com/v2/notify/abc", origin))
    }

    @Test
    fun refusesOtherPathsQueriesFragmentsAndUserinfo() {
        assertFalse(PushCallbackUrl.isValid("$origin/v2/notify/", origin))
        assertFalse(PushCallbackUrl.isValid("$origin/v2/notify/abc/def", origin))
        assertFalse(PushCallbackUrl.isValid("$origin/v2/notify/abc?x=1", origin))
        assertFalse(PushCallbackUrl.isValid("$origin/v2/notify/abc#x", origin))
        assertFalse(PushCallbackUrl.isValid("$origin/v2/notify/a%2Fb", origin))
        assertFalse(PushCallbackUrl.isValid("$origin/v2/notify/a.b", origin))
        assertFalse(PushCallbackUrl.isValid("https://user@relay.example.com/v2/notify/abc", origin))
        assertFalse(PushCallbackUrl.isValid("$origin/v1/notify/abc", origin))
        assertFalse(PushCallbackUrl.isValid("$origin/v2/notify/" + "a".repeat(1025), origin))
    }

    @Test
    fun refusesEverythingWithoutAValidOrigin() {
        assertFalse(PushCallbackUrl.isValid("$origin/v2/notify/abc", ""))
        assertFalse(PushCallbackUrl.isValid("http://relay.example.com/v2/notify/abc", "http://relay.example.com"))
    }

    @Test
    fun relayOriginsMustBeCanonicalHttpsOrigins() {
        assertEquals(origin, PushRelayOrigin.parse(origin))
        assertEquals(origin, PushRelayOrigin.parse("$origin/"))
        assertEquals("https://relay.example.com:8443", PushRelayOrigin.parse("https://relay.example.com:8443"))
        assertNull(PushRelayOrigin.parse(""))
        assertNull(PushRelayOrigin.parse(null))
        assertNull(PushRelayOrigin.parse("http://relay.example.com"))
        assertNull(PushRelayOrigin.parse("https://relay.example.com/path"))
        assertNull(PushRelayOrigin.parse("https://relay.example.com:443"))
        assertNull(PushRelayOrigin.parse("https://Relay.example.com"))
        assertNull(PushRelayOrigin.parse("https://u@relay.example.com"))
    }

    @Test
    fun envelopesNeedVersionTwoAndACanonicalRef() {
        val ref = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a"
        assertEquals(PushEnvelope(ref, "Ym94"), PushEnvelope.parse("""{"v":2,"ref":"$ref","box":"Ym94"}"""))
        assertNull(PushEnvelope.parse("""{"v":1,"ref":"$ref","box":"Ym94"}"""))
        assertNull(PushEnvelope.parse("""{"v":"2","ref":"$ref","box":"Ym94"}"""))
        assertNull(PushEnvelope.parse("""{"v":2,"ref":"${ref.uppercase()}","box":"Ym94"}"""))
        assertNull(PushEnvelope.parse("""{"v":2,"ref":"$ref"}"""))
        assertNull(PushEnvelope.parse(null))
        assertNull(PushEnvelope.parse("nope"))
    }
}
