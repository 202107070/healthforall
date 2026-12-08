package kr.health.assistant

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

enum class Phase(val label: String) {
    Idle("대기"), Listening("듣는 중"), Analyzing("분석 중"), Answering("답변 중"), Error("오류")
}

class VoiceViewModel internal constructor(
    private val request: suspend (String, String) -> String
) : ViewModel() {
    constructor() : this({ endpoint, question ->
        withContext(Dispatchers.IO) { ChatClient().requestAnswer(endpoint, question) }
    })

    var phase by mutableStateOf(Phase.Idle)
    var transcript by mutableStateOf("")
    var answer by mutableStateOf("")
    var message by mutableStateOf("")
    var retryRequest by mutableStateOf(false)
    var playRequested by mutableStateOf(false)

    fun fail(reason: String) {
        message = reason
        phase = Phase.Error
    }

    fun submit(endpoint: String) {
        if (phase == Phase.Analyzing) return
        retryRequest = false
        val question = transcript.trim()
        if (question.isEmpty()) {
            fail("인식된 문장이 없습니다. 다시 말해 주세요.")
            return
        }
        if (endpoint.isBlank()) {
            fail("음성 인식이 완료되었습니다. 답변을 받으려면 chat_endpoint에 서버 주소를 설정하세요.")
            return
        }
        phase = Phase.Analyzing
        message = ""
        viewModelScope.launch {
            try {
                answer = request(endpoint, question)
                phase = Phase.Answering
                playRequested = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: ReplyTooLarge) {
                fail("서버 답변이 너무 큽니다. 더 짧은 답변을 요청하세요.")
            } catch (e: JSONException) {
                fail("서버 응답에서 답변을 읽을 수 없습니다.")
            } catch (e: IOException) {
                retryRequest = true
                fail(e.localizedMessage ?: "서버 연결에 실패했습니다.")
            }
        }
    }
}
