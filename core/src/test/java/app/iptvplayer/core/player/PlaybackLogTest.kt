package app.iptvplayer.core.player

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PlaybackLogTest {
    @Test
    fun redactionPreservesTheOriginButNeverUntrustedPathsOrFragments() {
        assertEquals("https://provider.example:8443/***?username=***&password=***", redactStreamUrl("https://alice:secret@provider.example:8443/alice/secret/42.ts?username=alice&password=secret#private"))
        assertEquals("http://[::1]:8080/***?***", redactStreamUrl("http://[::1]:8080/private?unlabelled-secret"))
        assertEquals("***", redactStreamUrl("not a valid URL with secret"))
        assertEquals("***", redactStreamUrl("file:///private/password"))
    }

    @Test
    fun logHidesCredentialsInXtreamPathsAndAllQueryValues() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val log = PlaybackLog(ctx)
        log.record("https://alice:secret@provider.example/live/alice/secret/42.ts?username=alice&access_token=private#secret", "error")
        val line = log.read().lineSequence().last { it.isNotBlank() }
        assertTrue(line.contains("provider.example"))
        assertFalse(line.contains("alice"))
        assertFalse(line.contains("secret"))
        assertFalse(line.contains("private"))
    }

    @Test
    fun logDoesNotPersistQueryCredentials() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val log = PlaybackLog(ctx)
        log.record("http://provider.example/live?user=test&password=secret&token=abc", "error")
        val text = log.read()
        assertTrue(text.contains("password=***"))
        assertTrue(text.contains("token=***"))
        assertFalse(text.contains("secret"))
        assertFalse(text.contains("abc"))
    }

    @Test
    fun crashStackIsCapturedWithoutStreamCredentials() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val log = PlaybackLog(ctx)
        log.recordCrash(IllegalStateException("failed https://provider.example/live/alice/secret/42.ts?token=private"))
        val text = log.read()
        assertTrue(text.contains("IllegalStateException"))
        assertTrue(text.contains("provider.example"))
        assertFalse(text.contains("alice"))
        assertFalse(text.contains("private"))
    }
    @Test
    fun headersAndCrashSecretsAreMaskedInStoredAndExportedLogs() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val log = PlaybackLog(ctx)
        log.record(null, "ready")
        log.recordCrash(IllegalStateException("""
            failed HTTPS://aliceSentinel:passSentinel@provider.example/live/userSentinel/keySentinel/42?token=querySentinel
            User-Agent: agentSentinel private device
            Referer=https://ref.example/refSentinel
            Authorization: Bearer bearerSentinel
            Cookie: session=cookieSentinel
            {"User-Agent":"jsonAgentSentinel"}
            {"Referer":"jsonRefSentinel"}
            username=userSentinel password=passSentinel token=tokenSentinel
        """.trimIndent()))
        val target = java.io.File(ctx.cacheDir, "exported-log.txt")
        try {
            assertTrue(log.export(target))
            for (text in listOf(log.read(), target.readText(), java.io.File(ctx.filesDir, "playback-errors.log").readText())) {
                assertFalse(text.contains("Sentinel"))
                assertTrue(text.contains("IllegalStateException"))
                assertTrue(text.contains("PlaybackLogTest"))
                assertTrue(text.contains("ready"))
            }
        } finally {
            target.delete()
        }
    }

    @Test
    fun exportingAnOlderLogAlsoMasksHeadersAndCredentials() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        java.io.File(ctx.filesDir, "playback-errors.log").writeText(
            "User-Agent: oldAgentSentinel\nReferer: oldRefSentinel\nfailed https://oldUserSentinel:oldPassSentinel@provider.example/privateSentinel?token=oldTokenSentinel\n"
        )
        val target = java.io.File(ctx.cacheDir, "old-export.txt")
        try {
            assertTrue(PlaybackLog(ctx).export(target))
            assertFalse(target.readText().contains("Sentinel"))
        } finally {
            target.delete()
        }
    }

    @Test
    fun quotedJsonCredentialsAreMaskedInNewAndLegacyExports() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val log = PlaybackLog(ctx)
        val source = java.io.File(ctx.filesDir, "playback-errors.log")
        val target = java.io.File(ctx.cacheDir, "json-export.txt")
        val payload = """{"password":"secret","username":"userSentinel with spaces","access_token":"escaped\"quoteSentinel","token":"slash\\tokenSentinel","code":503}"""
        try {
            log.recordCrash(IllegalStateException(payload))
            val stored = source.readText()
            assertFalse(stored.contains("Sentinel"))
            assertFalse(stored.contains("\"secret\""))
            assertTrue(stored.contains("IllegalStateException"))
            assertTrue(stored.contains("PlaybackLogTest"))
            for (legacy in listOf(false, true)) {
                if (legacy) source.writeText("legacy crash\n$payload")
                assertTrue(log.export(target))
                for (text in listOf(log.read(), target.readText())) {
                    assertFalse(text.contains("Sentinel"))
                    assertFalse(text.contains("\"secret\""))
                    assertTrue(text.contains("\"code\":503"))
                }
            }
        } finally {
            target.delete()
        }
    }

}
