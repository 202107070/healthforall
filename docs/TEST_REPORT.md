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
