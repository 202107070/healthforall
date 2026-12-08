package kr.health.assistant

import java.io.ByteArrayInputStream
import java.io.IOException
import org.json.JSONException
import org.junit.Assert.*
import org.junit.Test

class VoiceStabilityTest {
    @Test fun settingsGrantSurvivesRecreationAndStartsOnce() {
        val restored = MicState.valueOf(MicState.InSettings.name)
        val pending = restored.afterSettings(true, false)
        assertEquals(MicState.StartPending, pending.consumeStart(false))
        val consumed = pending.consumeStart(true)
        assertEquals(MicState.Idle, consumed)
        assertEquals(MicState.Idle, consumed.afterSettings(true, false))
        assertEquals(MicState.Idle, MicState.valueOf(consumed.name).consumeStart(true))
    }

    @Test fun denialCanBeRetriedOrRequiresSettings() {
        assertEquals(MicState.Denied, MicState.Requesting.afterPermission(false, true))
        assertEquals(MicState.SettingsRequired, MicState.Requesting.afterPermission(false, false))
    }

    @Test fun leavingSettingsWithoutGrantDoesNotStart() {
        assertEquals(MicState.SettingsRequired, MicState.InSettings.afterSettings(false, false).consumeStart(true))
    }

    @Test fun rotationDuringPromptDoesNotLaunchAnotherRequest() {
        val restored = MicState.valueOf(MicState.Requesting.name)
        assertEquals(MicState.Requesting, restored.consumeStart(true))
        assertEquals(MicState.StartPending, restored.afterPermission(true, false))
    }

    @Test fun readyEngineEnablesKoreanOnce() {
        val ready = SpeechOutput.Waiting.initialized(true) { true }
        assertEquals(SpeechOutput.Ready, ready)
        assertEquals(ready, ready.initialized(true) { error("duplicate initialization") })
    }

    @Test fun failedEngineDoesNotAccessLanguage() {
        assertEquals(SpeechOutput.Failed, SpeechOutput.Waiting.initialized(false) { error("no engine") })
    }

    @Test fun missingKoreanIsReported() {
        assertEquals(SpeechOutput.KoreanUnavailable, SpeechOutput.Waiting.initialized(true) { false })
    }

    @Test fun lateCallbackCannotAccessClosedEngine() {
        assertEquals(SpeechOutput.Closed, SpeechOutput.Closed.initialized(true) { error("closed") })
    }

    private fun parse(body: String) = readChatReply(200) { body.byteInputStream() }

    @Test fun validKoreanAnswerIsTrimmed() {
        assertEquals("안녕하세요", parse("""{"answer":" 안녕하세요 "}"""))
    }

    @Test fun acceptsExactlyTheByteLimit() {
        val json = """{"answer":"가"}"""
        assertEquals("가", parse(json + " ".repeat(MAX_REPLY_BYTES - json.toByteArray().size)))
    }

    @Test fun oversizedBodyStopsAfterFirstExtraByteAndCloses() {
        var closed = false
        val stream = object : ByteArrayInputStream(ByteArray(MAX_REPLY_BYTES * 2)) {
            override fun close() { closed = true }
        }
        assertThrows(ReplyTooLarge::class.java) { readChatReply(200) { stream } }
        assertTrue(closed)
        assertEquals(MAX_REPLY_BYTES - 1, stream.available())
    }

    @Test fun invalidJsonOrAnswerFails() {
        for (json in listOf("{", "{}", """{"answer":"  "}""", """{"answer":7}""", """{"answer":null}""")) {
            assertThrows(JSONException::class.java) { parse(json) }
        }
    }

    @Test fun httpErrorSkipsBody() {
        for (status in listOf(301, 401, 500)) {
            assertThrows(IOException::class.java) { readChatReply(status) { error("unexpected body") } }
        }
    }
}
