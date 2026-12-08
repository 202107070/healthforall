# 테스트 보고서

2026-12-08 · STEP 3.5 · Windows, Android Studio, SDK 35, 디버그 변형. 아래 결과는 이번 작업에서 수행한 범위다.

| 대상 | 방법·환경 | 예상 결과 | 실제 결과 | 판정 |
|---|---|---|---|---|
| APK | Gradle `:app:assembleDebug` | 컴파일·패키징 완료 | 빌드 성공 | 성공 |
| 정적 바로가기 | `python -B -m unittest discover -s tests -v` | 런처 메뉴·라벨, 대상 선언, 마이크 권한·서비스 조회 일치 | 기존 테스트 3/3 통과 | 성공 |
| 런처·권한·STT | [README 실기기 절차](../README.md), 한국어 인식 기기 | 콜드 스타트, 권한 복구, 자막 갱신·최종 전사 | 기기 조작·발화 미수행 | 미실행 |
| API·TTS | 테스트 서버로 정상 JSON, HTTP 오류, 잘못된 JSON을 반환하고 중단·다시 듣기 실행 | 상태·답변 표시, 오류 안내, 음성 재생 및 재시도 | 서버 주소 미정, 재생 미검증 | 미실행 |

STEP 4에서는 기기 모델·OS·런처·음성 엔진, 테스트 서버 조건, 재현 절차와 결과를 추가한다. 정적 대상 확인은 실제 프로세스 종료 후 실행 검증을 대체하지 않는다.

## 2026-12-08 · STEP 4 · 기존 코드 검증

검토 범위는 추적 중인 Android 앱 전체, Gradle 구성, 기존 정적 테스트 및 설계 문서다.

| 점검 | 관측 결과 | 판정 |
|---|---|---|
| assembleDebug | Gradle 디버그 빌드 성공 | 통과 |
| testDebugUnitTest | Gradle 작업 성공. JVM 테스트 소스가 없어 기능 검증 건수는 0건 | 검증 대상 없음 |
| lintDebug | 오류 0, 경고 6. target SDK 관련 1건과 Gradle·compileSdk·AndroidX·Compose 버전 안내 5건 | 실행 완료 |
| Python unittest | 런처 메뉴, 대상 클래스, 마이크·서비스 선언 3/3 통과 | 통과 |
| APK 설치·앱 시작 | API 37 Medium Phone, x86_64. 첫 부팅 offline, 재시도 후 adb install 성공. am start -W 결과 MainActivity COLD, Status ok (9.687초) | 통과 |
| 정적 메뉴 등록 | 설치 후 dumpsys shortcut에서 voice_menu 및 Manifest 바로가기 플래그 확인 | 통과 |
| 런처·권한 UI | 가상 기기에서 Pixel Launcher, System UI, 시스템 프로세스 응답 없음 대화상자를 관측. 두 바로가기 터치·PID 종료 후 재실행은 검증하지 못함. 연결된 실기기 없음 | 환경 문제로 중단 |
| 서버 통합 | chat_endpoint가 비어 있고 서버 또는 테스트 대역 미제공 | 미실행 |

### 소스 점검 및 수정 제안

| 구분 | 확인한 구현과 한계 |
|---|---|
| 구현 | 단일 `:app` 모듈. MainActivity는 런처 진입과 고정 요청, VoiceActivity는 권한·STT·TTS, VoiceViewModel은 상태·HTTPS 요청을 담당한다. Gradle 8.13, AGP 8.13.2, Kotlin 2.0.21, Compose BOM 2025.02.00, minSdk 26, compile/targetSdk 35. |
| 구현 | Manifest의 MAIN/LAUNCHER, 정적 메뉴 메타데이터, 비공개 singleTop 음성 화면, RECORD_AUDIO·INTERNET, STT·TTS 서비스 조회가 코드와 일치한다. 고정 요청은 런처 지원 여부를 검사한다. |
| 구현 | STT에 ko-KR과 부분 결과를 요청하고 현재 인식기의 최종 콜백만 제출한다. TTS 언어 지정·긴 답변 분할·중단·재생과 오래된 콜백 무시 처리가 있다. |
| 구현 | 인식 결과·실패·화면 이탈 때 cancel/destroy, Activity 종료 때 TTS shutdown, HTTP finally에서 disconnect한다. 이는 코드 검토 결과이며 힙 누수 측정은 미실행이다. |
| 부분 구현 | 설정 복귀 시 권한 재검사와 응답 오류 안내는 있으나 아래 복원·오류 경로가 남는다. API는 JSON POST 클라이언트까지 구현됐다. |
| 미구현 또는 미확인 | 저장소에는 서버·사용자 인증·DB 구현 및 Android 단위·계측 테스트 소스가 없다. 서버 주소가 비어 있어 답변 생성부터 한국어 재생까지의 실연동은 미검증이다. |

| 우선순위 | 근거와 영향 | 승인 후 수정·검증 |
|---|---|---|
| 중간 | VoiceActivity.onCreate에서 저장된 거부 상태를 현재 권한으로 먼저 지운다. 설정에서 권한을 허용하는 동안 Activity가 재생성되면 pendingStart와 denied 모두 false여서 onResume의 자동 재시작이 누락될 수 있다. 일반적인 동일 Activity 복귀와 다른 경로다. | 설정 복귀 의도를 저장하고 재개 시 한 번 소비한다. 설정 체류 중 Activity를 재생성해 재검증한다. |
| 중간 | initSpeech에서 TTS 생성자 콜백이 필드 대입 전에 실행되면 null 검사에서 반환하여 speechReady가 계속 null일 수 있다. 재생 요청이 대기하는 조건부 위험이다. | 초기화 실패를 엔진 참조와 독립적으로 기록하고 초기화 결과와 엔진 할당 순서를 보장한다. 엔진 실패 때 답변과 오류 안내를 확인한다. |
| 중간 | requestAnswer가 응답 전체를 readText로 메모리에 올린다. 응답 크기 제한이 없어 비정상적으로 큰 응답에서 메모리 부족 위험이 있다. | 읽는 도중 바이트 상한을 적용하고 크기 초과 응답을 오류로 처리한다. 정상·초과·잘린 응답을 검증한다. |
| 낮음 | API 문서와 코드의 HTTPS·JSON·시간 제한은 일치한다. 아키텍처 문서의 ‘화면 이탈 시 재생 중단’은 진행 중 재생에 해당한다. 백그라운드에서 요청이 완료되면 다음 전면 복귀 때 새 답변이 재생될 수 있다. | 복귀 시 기대 동작을 확정한 뒤 회전·홈 이동과 복귀를 검증한다. |

실기기에서는 두 바로가기 각각 홈 이동 → `am kill` → `pidof` 빈 출력 → 런처 실행을 확인한다. 한국어 실제 발화·부분 자막, 설정 복귀, 반복 진입 뒤 마이크 해제, 한국어 음성 출력·중단·다시 듣기를 확인한다. API 통합은 제어 가능한 HTTPS 서버로 2xx·4xx·5xx·잘못된 JSON·시간 초과를 주입하고 회전 전후 요청 횟수를 기록한다.

## 2026-12-08 · STEP 4.1 · 안정성 수정 검증

| 검사 | 환경·기대 결과 | 실제 결과 |
|---|---|---|
| 디버그 빌드 | Android Studio Gradle, SDK 35, assembleDebug | 성공 |
| 권한 JVM 검사 | 설정 상태 복원·허용 후 한 번 시작, 일반/설정 필요 거부, 허용 없이 복귀, 요청 중 회전 | 4/4 통과 |
| TTS JVM 검사 | 초기화 성공 및 중복 콜백, 엔진 실패, 한국어 미지원, 종료 후 콜백 | 4/4 통과 |
| 응답 JVM 검사 | 정상 한국어 답변, 정확한 바이트 경계, 초과 시 읽기 중단·close, 잘못된 JSON·필드, HTTP 오류 | 5/5 통과 |
| 바로가기 회귀 | Python unittest, 메뉴·라벨·대상·권한 선언 | 3/3 통과 |
| lintDebug | 디버그 변형 정적 분석 | 오류 0, SDK·도구·라이브러리 버전 경고 7 |
| 실기기·실서버 | ADB 연결 기기 없음, 엔드포인트 미설정 | 미실행 |

JVM 테스트는 앱의 상태 전이와 응답 처리 로직을 호출한다. Android 권한 팝업과 영구 거부 시 OS 동작, 설정에서 Activity 재생성 후 실제 마이크 시작 횟수, 한국어 음성 재생·중단·다시 듣기, 런처 실행은 기기 검증 대상으로 남는다. HTTPS 타임아웃은 설정값을 확인했으며 실제 지연 서버로 측정하지 않았다.

## 2026-12-08 · STEP 4.2 · HTTPS 모의 서버

Windows, JVM, SDK 35. 실제 ChatClient의 HttpsURLConnection이 루프백 MockWebServer와 TLS 통신했다. 기본 신뢰 설정에서 테스트 인증서 거부, 테스트 CA 신뢰 시 호스트 이름 불일치 거부를 모두 검사했다.

| 범위 | 관측·검증 결과 |
|---|---|
| 정상 요청·상태 | /chat, POST, UTF-8 JSON 헤더 및 text, 한국어 answer 확인. 분석 중 중복 제출 시 서버 요청 1회. 화면이 읽는 answer와 TTS 시작 플래그, 답변 중 상태 확인 |
| HTTP·파싱 | 400/401/429/500, 빈 본문·깨진 JSON·answer 누락 각각 검사 |
| 스트림 크기 | 유효한 JSON 뒤에 공백을 채워 파싱 변수를 고정. 65,535·65,536바이트 허용, 65,537바이트 거부. Content-Length 없는 128 KiB chunked 거부 후 후속 요청 성공. 기존 단위 검사에서 상한+1에서 읽기 중단 및 스트림 close 확인 |
| 전송·취소·재시도 | 닫힌 포트로 실제 연결 거부 후 같은 질문 재시도 성공. TLS 본문 2초 지연에 테스트 읽기 제한 300ms로 실제 timeout 확인. 연결 timeout은 예외 주입으로 15초/45초 기본 설정과 finally disconnect 검증. 실제 TCP 연결을 15초간 지연시키는 시험은 미실행. 완료 결과 적용 직전 ViewModel scope 취소 시 답변·재생 플래그 미변경 |
| 회귀 | 기존 JVM 13 + 신규 HTTPS·상태 검사 18 = JVM 31 통과, 실패·건너뜀 0. Python Shortcut 정적 검사 3 통과. 합계 34 통과 |
| 빌드·배포 격리 | 일반 Debug 및 mock 옵션 Debug·Release 빌드 성공. aapt2 dump resources에서 localhost 주소·CA·mock 보안 XML이 mock Debug에는 있고 Release에는 없음을 확인 |
| 서버 실행 | 독립 서버를 시작하고 생성된 CA를 사용한 PC HTTPS 클라이언트에서 HTTP 200 및 한국어 JSON 수신. Windows Schannel curl은 로컬 CA 폐기 상태 확인 오류로 실패했고 Node HTTPS의 체인·호스트 검증으로 확인 |
| Lint | 오류 0, 경고 10. STEP 4 → 4.1의 6 → 7은 JVM 테스트용 org.json 버전 알림. 이번 7 → 10은 mockwebserver·okhttp-tls·coroutines-test 버전 알림. 세 의존성 모두 테스트·개발 서버 범위 |
| 실기기 | 연결된 휴대폰 없음. Compose 화면의 실제 표시, STT 발화, OS TTS에 대한 실제 호출·스피커 출력, 재생 중단·재시작 및 실제 Activity 종료는 미검증. [STEP 4.3 절차](MOCK_SERVER.md) 참조 |

## 2026-12-08 · STEP 5.1 · Express 백엔드

| 테스트 대상·방법 | 기대 결과 | 실제 결과 |
|---|---|---|
| Windows, npm 11.6.2, TypeScript 5.9.3 · Node.js 24.13.0 및 26.14.0에서 빌드·node:test | 빌드 성공, 모든 케이스 통과 | 빌드 성공. 동일한 백엔드 테스트 15건이 각 버전에서 15/15 통과, 실패·건너뜀 0 |
| 실제 루프백 HTTP 요청 | GET /health 200, Android 형식 POST /chat 200, 답변은 64 KiB 이내 한국어 문자열 | 두 정상 케이스 통과 |
| 입력·설정 검증 | 잘못된 JSON·누락·자료형·공백·빈 본문 400, 미지원 형식 415, 없는 경로 404, 유효하지 않은 환경 설정 거부 | 공통 JSON 오류와 환경 기본값·재정의 검증 통과 |
| UTF-8 입력 크기 경계 | JSON 본문 16,384바이트 허용, 16,385바이트 거부 | 각각 200, 413 |
| 배포 진입점 | NODE_ENV=production으로 dist/server.js를 별도 프로세스에서 기동한 뒤 상태·한국어 답변 조회 | 루프백에서 요청 2건 성공 후 테스트 프로세스 종료 |
| 기존 Shortcut 정적 검사 | 메뉴, 대상, 권한 리소스 회귀 없음 | Python 3/3 통과 |
| 운영 의존성 | npm audit --omit=dev | 검사 시점 알려진 취약점 0건 |
| 새 백엔드 ↔ Android 실기기 | 공인 TLS, 일반 Debug 앱의 한국어 발화·답변·재생 | 미실행. 이전 Mock 기기 결과와 별도로 검증 필요 |
