package kr.health.assistant

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.provider.Settings
import android.speech.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.ViewModelProvider
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class VoiceActivity : ComponentActivity() {
    private var recognizer: SpeechRecognizer? = null
    private var mic by mutableStateOf(MicState.Idle)
    private val denied get() = mic == MicState.Denied || mic == MicState.SettingsRequired
    private val model by lazy { ViewModelProvider(this)[VoiceViewModel::class.java] }
    private val listening get() = model.phase == Phase.Listening
    private var tts: TextToSpeech? = null
    private var speechOutput by mutableStateOf(SpeechOutput.Waiting)
    private var playbackId: String? = null
    private var resumed by mutableStateOf(false)

    private val requestMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        mic = mic.afterPermission(allowed, canAskAgain())
        if (!allowed) model.fail("마이크 권한이 필요합니다.")
        continueWhenVisible()
    }

    private val openSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        mic = mic.afterSettings(hasMic(), canAskAgain())
        continueWhenVisible()
    }

    private fun canAskAgain() = shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mic = savedInstanceState?.getString("micState")?.let(MicState::valueOf)
            ?: if (savedInstanceState == null) MicState.StartPending else MicState.Idle
        if (model.transcript.isEmpty()) model.transcript = savedInstanceState?.getString("text").orEmpty()
        initSpeech()
        setContent {
            LaunchedEffect(model.playRequested, speechOutput, resumed) {
                if (resumed && model.playRequested && speechOutput != SpeechOutput.Waiting) playAnswer()
            }
            MaterialTheme {
                Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("AI 건강 비서", style = MaterialTheme.typography.headlineMedium)
                    Text(model.phase.label)
                    speechOutput.error?.let { Text(it) }
                    Text(if (mic == MicState.Denied) "음성 인식을 사용하려면 마이크 권한을 다시 요청하세요."
                        else if (mic == MicState.SettingsRequired) "음성 인식에는 마이크 권한이 필요합니다. 앱 정보 → 권한 → 마이크에서 ‘앱 사용 중에만 허용’을 선택하세요."
                        else model.message.ifEmpty { if (model.phase == Phase.Idle) "한국어로 질문하세요." else "" })
                    if (model.transcript.isNotBlank()) Text("질문  " + model.transcript)
                    if (model.answer.isNotBlank()) Text("답변  " + model.answer)
                    if (model.phase == Phase.Answering) {
                        OutlinedButton(onClick = { stopPlayback() }) { Text("재생 중단") }
                    } else if (model.answer.isNotBlank()) {
                        OutlinedButton(onClick = {
                            model.phase = Phase.Answering
                            model.playRequested = true
                        }) { Text("다시 듣기") }
                    }
                    if (model.retryRequest) {
                        Button(onClick = { model.submit(getString(R.string.chat_endpoint)) }) { Text("요청 다시 시도") }
                    }
                    if (denied) {
                        Button(onClick = {
                            mic = MicState.InSettings
                            openSettings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null)))
                        }) { Text("앱 설정 열기") }
                    }
                    if (listening) {
                        OutlinedButton(onClick = { releaseRecognizer(); model.message = "인식을 취소했습니다." }) {
                            Text("취소")
                        }
                    } else if (model.phase != Phase.Analyzing && mic != MicState.SettingsRequired) {
                        Button(onClick = { mic = MicState.StartPending; continueWhenVisible() }) {
                            Text(if (denied) "권한 다시 확인" else "말하기")
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!listening && mic !in setOf(MicState.Requesting, MicState.InSettings, MicState.SettingsRequired)) {
            mic = MicState.StartPending
        }
        continueWhenVisible()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (denied && hasMic()) {
            mic = MicState.StartPending
        }
        continueWhenVisible()
    }

    private fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    private fun continueWhenVisible() {
        val next = mic.consumeStart(resumed)
        if (mic == next) return
        mic = next
        if (listening) return
        if (model.phase == Phase.Analyzing) return
        stopPlayback()
        if (getSystemService(KeyguardManager::class.java)?.isDeviceLocked == true) {
            model.message = "잠금을 해제하고 말하기를 누르세요."
            return
        }
        if (!hasMic()) {
            mic = MicState.Requesting
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            model.fail("음성 인식 서비스를 사용할 수 없습니다. 기기의 음성 입력 설정을 확인하세요.")
            return
        }
        model.answer = ""
        model.transcript = ""
        model.retryRequest = false
        try {
            startRecognition()
        } catch (e: RuntimeException) {
            releaseRecognizer()
            model.fail("음성 인식을 시작할 수 없습니다. 권한과 음성 입력 설정을 확인하세요.")
        }
    }

    private fun startRecognition() {
        val engine = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = engine
        engine.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                if (recognizer !== engine) return
                val result = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                releaseRecognizer()
                model.transcript = result.orEmpty()
                model.submit(getString(R.string.chat_endpoint))
            }
            override fun onError(error: Int) {
                if (recognizer !== engine) return
                if (!hasMic()) mic = mic.afterPermission(false, canAskAgain())
                releaseRecognizer()
                model.fail(when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "음성을 확인하지 못했습니다. 다시 말해 주세요."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "네트워크 연결을 확인하고 다시 시도하세요."
                    else -> "음성 입력을 사용할 수 없습니다. 마이크와 한국어 음성 서비스 설정을 확인하세요. (오류 $error)"
                })
            }
            override fun onEndOfSpeech() { if (recognizer === engine) model.message = "인식 중…" }
            override fun onReadyForSpeech(params: Bundle?) { if (recognizer === engine) model.message = "듣고 있어요." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                if (recognizer !== engine) return
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.let { model.transcript = it }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        model.phase = Phase.Listening
        model.message = "마이크 준비 중…"
        engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
        })
    }

    private fun releaseRecognizer() {
        val old = recognizer
        recognizer = null
        if (listening) model.phase = Phase.Idle
        old?.cancel()
        old?.destroy()
    }

    private fun initSpeech() {
        tts = TextToSpeech(applicationContext) { code ->
            // Always enqueue: the engine constructor may invoke its callback synchronously.
            Handler(Looper.getMainLooper()).post {
                speechOutput = speechOutput.initialized(code == TextToSpeech.SUCCESS) {
                    val engine = tts
                    engine != null && engine.isLanguageAvailable(Locale.KOREAN) >= 0 &&
                        engine.setLanguage(Locale.KOREAN) >= 0
                }
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = finishPlayback(id, false)
            @Deprecated("Android callback")
            override fun onError(id: String?) = finishPlayback(id, true)
        })
    }

    private fun finishPlayback(id: String?, failed: Boolean) {
        runOnUiThread {
            if (id == null || id.substringBefore('/') != playbackId) return@runOnUiThread
            if (failed) {
                stopPlayback()
                model.fail("음성을 재생하지 못했습니다.")
            } else if (id.endsWith("/end")) {
                playbackId = null
                model.phase = Phase.Idle
                model.message = "답변 재생을 마쳤습니다."
            }
        }
    }

    private fun playAnswer() {
        model.playRequested = false
        if (speechOutput != SpeechOutput.Ready) {
            model.fail("한국어 음성 출력을 사용할 수 없습니다. 기기의 음성 합성 설정을 확인하세요.")
            return
        }
        model.message = "답변을 읽고 있어요."
        val id = java.util.UUID.randomUUID().toString()
        playbackId = id
        val chunks = model.answer.chunked(TextToSpeech.getMaxSpeechInputLength())
        for ((index, chunk) in chunks.withIndex()) {
            val suffix = if (index == chunks.lastIndex) "end" else index.toString()
            if (tts?.speak(chunk, TextToSpeech.QUEUE_ADD, null, "$id/$suffix") != TextToSpeech.SUCCESS) {
                finishPlayback("$id/$suffix", true)
                break
            }
        }
    }

    private fun stopPlayback() {
        model.playRequested = false
        playbackId = null
        tts?.stop()
        if (model.phase == Phase.Answering) {
            model.phase = Phase.Idle
            model.message = "답변 재생을 중단했습니다."
        }
    }

    override fun onDestroy() {
        releaseRecognizer()
        speechOutput = SpeechOutput.Closed
        playbackId = null
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    override fun onPause() {
        resumed = false
        stopPlayback()
        if (listening) model.message = "다시 시작하려면 말하기를 누르세요."
        releaseRecognizer()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("micState", mic.name)
        outState.putString("text", model.transcript)
    }
}
