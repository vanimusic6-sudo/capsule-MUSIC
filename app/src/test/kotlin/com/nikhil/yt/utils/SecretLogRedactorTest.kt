package com.nikhil.yt.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretLogRedactorTest {
    @Test fun bearerAndCookieAreRedacted() {
        val result = SecretLogRedactor.redact("Authorization: Bearer abcdefghijklmno\nCookie: SID123456; CUSTOM=otherSecret\ncode=403")
        assertFalse(result.contains("abcdefghijklmno"))
        assertFalse(result.contains("SID123456"))
        assertFalse(result.contains("otherSecret"))
        assertTrue(result.contains("403"))
    }

    @Test fun basicAndSignedStreamUrlAreRedacted() {
        val result = SecretLogRedactor.redact(
            "Authorization: Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==\n" +
                "https://cdn.example/media?sig=keepThisPrivate&lsig=alsoPrivate&n=secretNonce&status=200"
        )
        assertFalse(result.contains("QWxhZGRpbjpvcGVuIHNlc2FtZQ"))
        assertFalse(result.contains("keepThisPrivate"))
        assertFalse(result.contains("alsoPrivate"))
        assertFalse(result.contains("secretNonce"))
        assertFalse(result.contains("https://"))
        assertTrue(result.contains("[URL_REDACTED]"))
    }

    @Test fun queryKeyIsNeverExported() {
        val result = SecretLogRedactor.redact("join capsule://together?sid=room123&key=neverPrintThis")
        assertFalse(result.contains("neverPrintThis"))
        assertTrue(result.contains("[URL_REDACTED]"))
    }
}
