package kr.health.assistant

internal enum class MicState {
    Idle, StartPending, Requesting, Denied, SettingsRequired, InSettings;

    fun afterPermission(granted: Boolean, canAskAgain: Boolean): MicState = when {
        granted -> StartPending
        canAskAgain -> Denied
        else -> SettingsRequired
    }

    fun afterSettings(granted: Boolean, canAskAgain: Boolean): MicState =
        if (this == InSettings) afterPermission(granted, canAskAgain) else this

    fun consumeStart(visible: Boolean): MicState =
        if (this == StartPending && visible) Idle else this
}

internal enum class SpeechOutput(val error: String? = null) {
    Waiting, Ready, Failed("음성 엔진을 초기화하지 못했습니다."),
    KoreanUnavailable("한국어 음성이 설치되어 있는지 음성 합성 설정을 확인하세요."), Closed;

    fun initialized(success: Boolean, enableKorean: () -> Boolean): SpeechOutput = when {
        this != Waiting -> this
        !success -> Failed
        enableKorean() -> Ready
        else -> KoreanUnavailable
    }
}
