package kr.health.assistant

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONException
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLHandshakeException

@OptIn(ExperimentalCoroutinesApi::class)
class ChatIntegrationTest {
    private val tls = MockIdentity()
    private val server = MockWebServer()
    private val main = StandardTestDispatcher()
    private lateinit var endpoint: String
    private val client = ChatClient(open = ::open)

    private fun open(url: URL) = (url.openConnection() as HttpsURLConnection).apply {
        sslSocketFactory = tls.client.sslSocketFactory()
    }

    @Before fun start() {
        Dispatchers.setMain(main)
        server.useHttps(tls.server.sslSocketFactory(), false)
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        endpoint = "https://localhost:" + server.port + "/chat"
    }

    @After fun stop() {
        try { server.shutdown() } finally { Dispatchers.resetMain() }
    }

    private fun answer(scenario: String): String {
        server.enqueue(mockReply(scenario))
        return client.requestAnswer(endpoint, "테스트 질문")
    }

    @Test fun postContractAndPresentationState() {
        server.enqueue(mockReply("ok"))
        val model = VoiceViewModel { url, text -> client.requestAnswer(url, text) }
        model.transcript = "  테스트 질문  "
        model.submit(endpoint)
        assertEquals(Phase.Analyzing, model.phase)
        model.submit(endpoint)
        main.scheduler.runCurrent()
        val req = requireNotNull(server.takeRequest(1, TimeUnit.SECONDS))
        assertEquals("POST", req.method)
        assertEquals("/chat", req.path)
        assertEquals("application/json; charset=utf-8", req.getHeader("Content-Type"))
        assertEquals("테스트 질문", JSONObject(req.body.readUtf8()).getString("text"))
        assertEquals(1, server.requestCount)
        assertEquals(Phase.Answering, model.phase)
        assertEquals(MOCK_ANSWER, model.answer)
        assertTrue(model.playRequested)
    }

    private fun httpError(code: Int) {
        val error = assertThrows(IOException::class.java) { answer(code.toString()) }
        assertTrue(error.message.orEmpty().contains(code.toString()))
    }

    @Test fun badRequest() = httpError(400)
    @Test fun unauthorized() = httpError(401)
    @Test fun throttled() = httpError(429)
    @Test fun serverError() = httpError(500)

    @Test fun emptyBody() { assertThrows(JSONException::class.java) { answer("empty") } }
    @Test fun malformedJson() { assertThrows(JSONException::class.java) { answer("invalid") } }
    @Test fun missingField() { assertThrows(JSONException::class.java) { answer("missing") } }

    @Test fun belowLimit() { assertEquals(MOCK_ANSWER, answer("65535")) }
    @Test fun atLimit() { assertEquals(MOCK_ANSWER, answer("65536")) }
    @Test fun overLimit() { assertThrows(ReplyTooLarge::class.java) { answer("65537") } }
    @Test fun chunkedOverLimitThenSuccessfulRequest() {
        assertThrows(ReplyTooLarge::class.java) { answer("chunked") }
        assertEquals(MOCK_ANSWER, answer("ok"))
    }

    @Test fun rejectsUntrustedCertificate() {
        assertThrows(SSLHandshakeException::class.java) { ChatClient().requestAnswer(endpoint, "test") }
    }

    @Test fun hostnameIsChecked() {
        assertThrows(IOException::class.java) {
            client.requestAnswer(endpoint.replace("localhost", "127.0.0.1"), "test")
        }
    }

    @Test fun readTimeoutOverTls() {
        server.enqueue(mockReply("ok").setBodyDelay(2, TimeUnit.SECONDS))
        assertThrows(SocketTimeoutException::class.java) {
            ChatClient(::open, 300).requestAnswer(endpoint, "test")
        }
    }

    @Test fun connectTimeoutConfigurationAndCleanup() {
        var disconnected = false
        val connection = object : HttpsURLConnection(URL(endpoint)) {
            override fun getOutputStream(): OutputStream {
                assertEquals(15000, connectTimeout)
                assertEquals(45000, readTimeout)
                throw SocketTimeoutException("connect timed out")
            }
            override fun disconnect() { disconnected = true }
            override fun connect() {}
            override fun usingProxy() = false
            override fun getCipherSuite() = ""
            override fun getLocalCertificates(): Array<Certificate>? = null
            override fun getServerCertificates(): Array<Certificate> = emptyArray()
        }
        assertThrows(SocketTimeoutException::class.java) {
            ChatClient(open = { connection }).requestAnswer(endpoint, "test")
        }
        assertTrue(disconnected)
    }

    @Test fun connectionRefusedThenRetry() {
        val closedPort = java.net.ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val model = VoiceViewModel { url, text -> client.requestAnswer(url, text) }
        model.transcript = "테스트 질문"
        model.submit("https://127.0.0.1:" + closedPort + "/chat")
        main.scheduler.runCurrent()
        assertEquals(Phase.Error, model.phase)
        assertTrue(model.retryRequest)
        assertFalse(model.playRequested)
        server.enqueue(mockReply("ok"))
        model.submit(endpoint)
        main.scheduler.runCurrent()
        assertFalse(model.retryRequest)
        assertEquals(MOCK_ANSWER, model.answer)
    }

    @Test fun clearedScopeIgnoresPendingReply() {
        val gate = CompletableDeferred<Unit>()
        server.enqueue(mockReply("ok"))
        val model = VoiceViewModel { url, text ->
            val response = client.requestAnswer(url, text)
            gate.await()
            response
        }
        model.transcript = "테스트 질문"
        model.submit(endpoint)
        main.scheduler.runCurrent()
        assertEquals(1, server.requestCount)
        model.viewModelScope.cancel()
        gate.complete(Unit)
        main.scheduler.runCurrent()
        assertEquals("", model.answer)
        assertFalse(model.playRequested)
    }
}
