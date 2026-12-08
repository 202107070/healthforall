package kr.health.assistant

import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

internal class ChatClient(
    private val open: (URL) -> HttpsURLConnection = { it.openConnection() as HttpsURLConnection },
    private val readTimeoutMs: Int = 45000
) {
    fun requestAnswer(endpoint: String, question: String): String {
        val url = URL(endpoint)
        if (url.protocol != "https") throw IOException("HTTPS 서버 주소가 필요합니다.")
        val connection = open(url)
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = readTimeoutMs
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use {
                it.write(JSONObject().put("text", question).toString())
            }
            return readChatReply(connection.responseCode) { connection.inputStream }
        } finally {
            connection.disconnect()
        }
    }
}
