package kr.health.assistant

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import org.json.JSONException
import org.json.JSONObject

internal const val MAX_REPLY_BYTES = 64 * 1024
internal class ReplyTooLarge : IOException()

internal fun readChatReply(status: Int, openBody: () -> InputStream): String {
    if (status !in 200..299) throw IOException("서버 요청에 실패했습니다 (HTTP $status).")
    val body = openBody().use { input ->
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val remaining = MAX_REPLY_BYTES - bytes.size()
            val count = input.read(buffer, 0, minOf(buffer.size, remaining + 1))
            if (count < 0) break
            if (count > remaining) throw ReplyTooLarge()
            bytes.write(buffer, 0, count)
        }
        bytes.toString("UTF-8")
    }
    return (JSONObject(body).opt("answer") as? String)?.trim()?.takeIf { it.isNotEmpty() }
        ?: throw JSONException("answer")
}
