package com.aura.ai

import com.aura.ai.core.net.UrlPolicy
import com.aura.ai.core.net.UrlPolicy.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlPolicyTest {
    @Test fun httpsIsAlwaysSecure() {
        assertEquals(Verdict.SECURE, UrlPolicy.check("https://api.openai.com/v1"))
        assertEquals(Verdict.SECURE, UrlPolicy.check("HTTPS://openrouter.ai/api/v1"))
        assertEquals(Verdict.SECURE, UrlPolicy.check("https://192.168.1.5:1234/v1"))
    }
    @Test fun localAndPrivateHttpIsAllowed() {
        listOf("http://localhost:11434", "http://127.0.0.1:1234/v1", "http://10.0.2.2:11434", "http://192.168.1.20:1234/v1",
            "http://172.16.0.9", "http://172.31.255.1", "http://100.100.5.5:11434", "http://169.254.1.1", "http://[::1]:8080/v1",
            "http://mypc.local:1234", "http://ollama:11434", "http://user:pw@192.168.0.2/v1").forEach {
            assertEquals(Verdict.LOCAL_HTTP, UrlPolicy.check(it))
        }
    }
    @Test fun remoteHttpIsInsecure() {
        listOf("http://api.openai.com/v1", "http://8.8.8.8", "http://172.32.0.1", "http://172.15.0.1", "http://100.128.0.1",
            "http://example.com:1234/v1", "http://192.169.0.1").forEach {
            assertEquals(Verdict.INSECURE_REMOTE, UrlPolicy.check(it))
        }
    }
    @Test fun credentialsAreBlockedOnlyOnRemoteHttp() {
        assertTrue(UrlPolicy.blocksCredentials("http://api.example.com/v1", true))
        assertFalse(UrlPolicy.blocksCredentials("http://api.example.com/v1", false))
        assertFalse(UrlPolicy.blocksCredentials("http://192.168.1.2:1234/v1", true))
        assertFalse(UrlPolicy.blocksCredentials("https://api.example.com/v1", true))
    }
    @Test fun garbageIsInvalid() {
        assertEquals(Verdict.INVALID, UrlPolicy.check("ftp://x"))
        assertEquals(Verdict.INVALID, UrlPolicy.check(""))
        assertEquals(Verdict.INVALID, UrlPolicy.check("http://"))
        assertEquals("example.com", UrlPolicy.host("http://user@Example.com:80/x?y"))
    }
}
