package kr.health.assistant

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

internal class MockIdentity {
    val ca = HeldCertificate.Builder().commonName("Voice local test CA").certificateAuthority(0).build()
    private val leaf = HeldCertificate.Builder().commonName("localhost")
        .addSubjectAlternativeName("localhost").signedBy(ca).build()
    val server = HandshakeCertificates.Builder().heldCertificate(leaf, ca.certificate).build()
    val client = HandshakeCertificates.Builder().addTrustedCertificate(ca.certificate).build()
}

internal const val MOCK_ANSWER = "테스트 음성 답변입니다."

internal fun mockReply(scenario: String): MockResponse {
    val json = JSONObject().put("answer", MOCK_ANSWER).toString()
    val reply = MockResponse().setHeader("Content-Type", "application/json; charset=utf-8")
    return when (scenario) {
        "ok" -> reply.setBody(json)
        "400", "401", "429", "500" -> reply.setResponseCode(scenario.toInt())
        "empty" -> reply.setBody("")
        "invalid" -> reply.setBody("{")
        "missing" -> reply.setBody("{}")
        "slow" -> reply.setBody(json).setBodyDelay(50, TimeUnit.SECONDS)
        "65535", "65536", "65537", "chunked" -> {
            val size = if (scenario == "chunked") 131072 else scenario.toInt()
            val body = json + " ".repeat(size - json.toByteArray().size)
            if (scenario == "chunked") reply.setChunkedBody(body, 2048) else reply.setBody(body)
        }
        else -> reply.setResponseCode(400)
    }
}

object DeviceMockServer {
    @JvmStatic fun main(args: Array<String>) {
        val dir = File(args.single())
        val scenario = File(dir, "scenario.txt")
        val identity = MockIdentity()
        Logger.getLogger(MockWebServer::class.java.name).level = Level.WARNING
        val server = MockWebServer()
        server.useHttps(identity.server.sslSocketFactory(), false)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.method != "POST" || request.path != "/chat") return MockResponse().setResponseCode(404)
                val question = runCatching { JSONObject(request.body.readUtf8()).opt("text") }.getOrNull()
                if (question !is String || question.isBlank()) return MockResponse().setResponseCode(400)
                return mockReply(scenario.readText().trim().removePrefix("\uFEFF"))
            }
        }
        server.start(InetAddress.getByName("127.0.0.1"), 8443)
        val cert = File(dir, "res/raw/voice_mock_ca.pem")
        cert.parentFile.mkdirs()
        cert.writeText(identity.ca.certificatePem())
        scenario.writeText("ok")
        Runtime.getRuntime().addShutdownHook(Thread { server.shutdown() })
        println("Ready: https://localhost:8443/chat ; scenario file: " + scenario.absolutePath)
        CountDownLatch(1).await()
    }
}
