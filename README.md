# AI Health Assistant · Android 바로가기

Android Studio에서 이 폴더를 열고 SDK Platform 35와 JDK 17 이상으로 동기화한다. Windows에서는 `gradlew.bat :app:assembleDebug`, 연결된 기기에 설치할 때는 `gradlew.bat :app:installDebug`를 실행한다. 첫 동기화에는 Google Maven, Maven Central 및 Gradle 배포 서버 접근이 필요하다. macOS·Linux에서는 `sh gradlew :app:installDebug`를 사용할 수 있다.

## 변경 파일

- MainActivity.kt는 Compose 홈과 고정 요청을 제공한다. 홈 앱 지원 여부를 먼저 조회하고 고정 확인은 런처가 처리한다. 요청 반환값을 설치 완료로 표시하지 않는다.
- shortcuts.xml은 설치 시 등록되는 정적 메뉴이고, AndroidManifest.xml은 런처 연결과 비공개 VoiceActivity, 마이크 권한 및 음성 서비스 조회를 선언한다. 고정 아이콘과 정적 메뉴는 서로 다른 ID를 사용해 각자의 라벨을 유지한다.
- VoiceActivity.kt는 전면 진입 시 권한을 확인하고 한국어 음성을 한 번 인식한다. 거절 시 앱별 설정 이동, 허용 후 복귀 시 인식 시작, 음성 서비스 오류 시 재시도를 제공한다. 결과는 화면에 표시한다. 시스템 인식 엔진은 기기 설정에 따라 네트워크를 사용할 수 있다.
- strings.xml과 ic_health.xml은 바로가기 이름과 아이콘을 제공한다. Gradle 설정과 Wrapper는 독립 실행 프로젝트를 구성한다.

## 테스트

`python -m unittest discover -s tests -v`는 정적 메뉴의 런처 연결, 표시 이름, 대상 클래스와 매니페스트 선언을 검사한다. 다음 항목은 지원 런처와 한국어 인식 서비스가 있는 기기에서 확인한다.

| 조건 | 조작과 기대 결과 |
|---|---|
| API 26 이상, 새 설치 | 앱을 열고 홈 화면 추가 → 런처에서 수락 → ‘건강 비서’ 아이콘 확인. 고정 요청을 취소한 경우 완료 메시지가 뜨지 않아야 한다. |
| 앱 아이콘 길게 누름 | ‘AI 건강 비서 실행’ 선택 → 비서 화면. 최초 권한 허용 후 한국어 문장을 말하면 인식 결과가 표시된다. |
| 프로세스 종료 | 홈 버튼으로 앱을 백그라운드로 보낸 뒤 `adb shell am kill kr.health.assistant` 실행. `adb shell pidof kr.health.assistant` 출력이 없는 상태에서 고정 아이콘으로 실행. 동일 과정을 정적 메뉴에서도 반복한다. |
| 마이크 권한 거절 | 음성 입력 없이 안내 표시 → 앱 설정 열기 → 권한 → 마이크 허용 → 뒤로 돌아오면 인식 시작. 계속 거절해도 설정으로 이동할 수 있어야 한다. |
| API 30 이상 | ‘이번만 허용’과 권한 철회 후 재진입을 각각 확인한다. 음성 서비스가 없는 에뮬레이터에서는 서비스 안내를 확인한다. |
| API 31 이상, API 35 이상 | 마이크 접근을 시스템에서 끄거나 화면을 잠갔을 때 상태를 확인한다. 다시 켠 후 말하기로 재시도한다. 화면 회전·홈 이동 후 녹음이 자동 반복되지 않아야 한다. |
| 런처 고정 미지원 | 고정 버튼을 눌렀을 때 대체 안내가 나타나고 앱 안의 말하기는 사용할 수 있어야 한다. |

최소 API는 26, compileSdk와 targetSdk는 35다. 설치 가능 범위와 별도로 바로가기 노출은 기본 홈 앱에, 실제 전사 품질은 설치된 한국어 음성 엔진에 의존한다.

공식 문서 · [바로가기 생성](https://developer.android.com/develop/ui/compose/system/shortcuts/creating-shortcuts) · [ShortcutManagerCompat](https://developer.android.com/reference/androidx/core/content/pm/ShortcutManagerCompat) · [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer) · [런타임 권한](https://developer.android.com/training/permissions/requesting)

## 현재 음성 비서와 설정

Kotlin·Compose Material 3 기반 단일 `:app` 모듈이다. `app/src/main`에는 화면·음성 처리·런처 리소스, `tests/`에는 Python 정적 검사가 있다. VoiceViewModel이 최종 전사 문장을 HTTPS로 전송하고 VoiceActivity가 중간 자막, 답변, 한국어 TTS와 재생 제어를 제공한다.

현재 Android 앱에 필수 환경변수는 없다. 서버가 준비되면 `app/src/main/res/values/strings.xml`의 `chat_endpoint`에 경로까지 포함한 전체 HTTPS URL을 지정하고 다시 빌드한다. 빈 값이면 전사까지 확인할 수 있다. 기기에서 새 서버를 사용할 때는 일반 Debug 빌드를 설치한다. `voiceMock` 옵션은 기존 Mock Server를 선택한다.

## 백엔드 실행

Node.js 26 LTS 또는 24 LTS와 npm을 사용한다. 저장소 루트의 PowerShell에서 다음을 실행한다.

```powershell
Set-Location backend
npm.cmd ci
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
npm.cmd run dev
```

개발 서버는 소스 변경 시 재시작한다. 기본 주소는 `http://127.0.0.1:3000`이다. 다른 터미널에서 `Invoke-RestMethod http://127.0.0.1:3000/health`로 확인한다. 배포용 코드는 `npm.cmd run build`로 컴파일하고 `npm.cmd start`로 실행한다. 자동 테스트는 `npm.cmd test`로 실행한다.

| 환경변수 | 기본값 | 용도 |
|---|---|---|
| HOST | 127.0.0.1 | 서버가 수신할 인터페이스 |
| PORT | 3000 | 내부 HTTP 포트, 1~65535 |
| NODE_ENV | development | development, test, production 중 하나 |

### OpenAI 개발 모드

기본 `OPENAI_ENABLED=false`에서는 키 없이 고정 응답과 전체 모의 테스트를 실행할 수 있다. SDK 네트워크 전송은 테스트에서만 교체한다. 실제 호출은 STEP 5.4 승인 후 서버의 비공개 환경변수 또는 Git에서 제외된 `backend/.env`로 설정한다. 기존 환경 파일은 덮어쓰지 않는다.

| 변수 | 초기값 | 의미 |
|---|---|---|
| OPENAI_ENABLED | false | true일 때 개발 환경과 루프백 바인딩을 요구한다. |
| OPENAI_API_KEY / OPENAI_MODEL | 키 없음 / 예시 gpt-5.4-mini | 활성화 시 둘 다 필수. 짧은 한국어 답변의 비용과 지연을 평가할 후보 모델이다. |
| OPENAI_DEV_TOKEN | 없음 | 키와 다른 무작위 개발 비밀값(32자 이상). 승인된 로컬 도구에서만 Authorization Bearer 헤더로 보낸다. |
| OPENAI_TIMEOUT_MS / OPENAI_MAX_OUTPUT_TOKENS / OPENAI_MAX_RETRIES | 30000 / 512 / 0 | 요청 전체 기한은 최대 40000ms다. 출력 한도는 16~4096, 재시도는 0~2다. |
| OPENAI_REQUESTS_PER_MINUTE / OPENAI_MAX_CONCURRENT / OPENAI_DAILY_LIMIT | 6 / 2 / 50 | 한 프로세스의 최근 60초, 동시 처리, UTC 날짜별 한도다. |

키와 개발 토큰은 서버·승인된 개발 도구에서 관리한다. 실제 호출에는 로컬 루프백 서버를 사용한다. 공개 프록시에 토큰을 자동 삽입하거나 앱에 토큰을 포함하면 안 된다. 아래 HTTPS 절차는 고정 응답용이다. 모델 접근 권한과 한국어 답변 품질은 STEP 5.4에서 확인한다. [Responses API](https://developers.openai.com/api/reference/typescript/resources/responses/methods/create) · [모델 사양](https://developers.openai.com/api/docs/models/gpt-5.4-mini)

### Android에서 HTTPS로 연결하기

1. 기기에서 접속할 도메인의 DNS를 TLS 프록시로 연결하고 해당 도메인용 공인 인증서를 설정한다. 예를 들어 같은 호스트의 Caddy에서 아래 도메인을 실제 소유한 도메인으로 교체한다. 자동 인증서 발급을 사용하려면 외부에서 80·443 포트에 접근할 수 있어야 한다.
2. 프록시는 경로와 요청 본문을 유지해 루프백 백엔드로 전달한다. 프록시와 앱 서버 양쪽의 로그에서 본문 수집을 끈다.
3. 기기 브라우저로 `https://<실제 도메인>/health`의 정상 응답을 확인한다. `chat_endpoint`에 같은 도메인의 전체 `https://<실제 도메인>/chat` 주소를 지정해 일반 Debug 앱을 다시 빌드하고 합성 질문으로 음성 답변을 확인한다. Android 기본 인증서 및 호스트 이름 검증을 유지한다.

```caddyfile
api.example.com {
    reverse_proxy 127.0.0.1:3000
}
```

기본 모드의 응답은 고정 테스트 문장이다. 인증 도입 전 기기 검증에는 접근을 제한한 테스트 환경과 합성 입력을 사용한다.

## 개발 문서

새 작업은 [개발 규칙](AGENTS.md)과 [작업 목록](docs/TASKS.md)에서 시작한다. 기능 범위는 [요구사항](docs/REQUIREMENTS.md), 구현 구조는 [아키텍처](docs/ARCHITECTURE.md), 서버 경계는 [API](docs/API_SPEC.md)와 [데이터베이스](docs/DATABASE.md)에 기록한다. [개발 이력](docs/DEVELOPMENT_LOG.md), [검증 결과](docs/TEST_REPORT.md), [기술 결정](docs/DECISIONS.md)은 변경이 있을 때 갱신한다.
