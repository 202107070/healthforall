package kr.health.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var notice by rememberSaveable { mutableStateOf("") }
            MaterialTheme {
                Column(Modifier.safeDrawingPadding().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("건강 비서", style = MaterialTheme.typography.headlineMedium)
                    Button(onClick = { startActivity(voiceIntent()) }) { Text("말하기") }
                    OutlinedButton(onClick = { notice = requestShortcut() }) {
                        Text("홈 화면에 건강 비서 추가")
                    }
                    if (notice.isNotBlank()) Text(notice)
                }
            }
        }
    }

    private fun voiceIntent() = Intent(this, VoiceActivity::class.java)
        .setAction(Intent.ACTION_VIEW)

    private fun requestShortcut(): String {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            return "현재 홈 앱은 바로가기 고정을 지원하지 않습니다. 말하기 버튼을 이용하세요."
        }
        val shortcut = ShortcutInfoCompat.Builder(this, "voice_pin")
            .setShortLabel(getString(R.string.pin_voice))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_health))
            .setIntent(voiceIntent())
            .build()
        return if (ShortcutManagerCompat.requestPinShortcut(this, shortcut, null)) {
            "바로가기 추가를 요청했습니다. 홈 앱의 안내를 확인하세요."
        } else {
            "홈 앱에서 요청을 처리하지 못했습니다."
        }
    }
}
