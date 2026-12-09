# 개발 이력

## 2026-12-08 · STEP 3.5 · Git 연결 및 문서 관리 체계

- 목적은 단독 개발의 세션 인계와 검증 근거 보존이다.
- 로컬 main을 초기화하고 origin을 등록했다. 원격 조회 성공, 브랜치 목록은 비어 있었다.
- 변경 파일은 루트의 AGENTS.md, README.md, .gitignore와 docs의 REQUIREMENTS.md, ARCHITECTURE.md, DATABASE.md, API_SPEC.md, DEVELOPMENT_LOG.md, TASKS.md, TEST_REPORT.md, DECISIONS.md다.
- 기존 README의 실기기 절차를 보존하고 구현·검증·계획을 구분했다. 서비스 소스 변경은 없다.
- 디버그 빌드와 정적 테스트 3건 통과. 서버 주소와 DB 스키마 미확정, 실기기·TTS 통합 결과 미확인.
- 다음은 [STEP 4 — 기존 코드 검증 및 통합 테스트](TASKS.md)다.

## 2026-12-08 · STEP 4 · 기존 코드 검증 및 통합 테스트 (진행 중)

- 전체 앱 소스와 Gradle·Manifest·설계 문서를 검토했다. 이번 변경 파일은 TASKS.md, TEST_REPORT.md, DEVELOPMENT_LOG.md다.
- 디버그 빌드 성공, Python 검사 3건 통과, Lint 경고 6건. Gradle JVM 테스트 소스는 없다.
- 권한 복원, TTS 초기화, 응답 크기 제한에 대한 수정 제안을 [점검 결과](TEST_REPORT.md)에 기록했다. 소스 수정은 승인 대기다.
- 한국어 지원 기기와 테스트 HTTPS 서버를 준비해 두 바로가기의 콜드 스타트, 권한 복구, 음성 입출력 및 서버 오류 경로를 검증한다.

## 2026-12-08 · STEP 4.1 · 기존 Android 코드 안정성 개선

- VoiceActivity와 새 VoiceSession.kt에 권한 설정 왕복·시작 대기 상태 보존, 재요청 가능 여부 구분, TTS 초기화·종료 처리를 반영했다.
- VoiceViewModel과 새 ChatReply.kt에 스트림 기반 64 KiB 응답 제한을 적용했다. 기존 연결 15초·읽기 45초 및 플랫폼 HTTPS 검증을 유지한다.
- app/build.gradle.kts에 JVM 테스트 의존성을 추가하고 VoiceStabilityTest.kt에서 상태 전이와 응답 경계를 검사한다. API_SPEC, ARCHITECTURE, TASKS, TEST_REPORT를 갱신했다.
- 디버그 빌드 성공, JVM 13/13·기존 정적 테스트 3/3 통과. Lint 오류 0, 경고 7. 다음 작업은 실제 기기에서 설정 복귀, 회전, 한국어 STT/TTS 및 바로가기 실행 검증이다.

## 2026-12-08 · STEP 4.2 · HTTPS Mock Server 통합 테스트

- 기준 1ab83f4. HTTPS 요청 코드를 ChatClient로 분리하고 VoiceViewModel은 기존 상태와 API 계약을 유지한다.
- JVM 테스트에 MockWebServer, 테스트 CA와 제어 가능한 메인 디스패처를 추가했다. 독립 서버를 실행하는 동안 Windows가 Android R.jar를 잠그던 문제는 서버 실행 클래스패스에서 Android 산출물 JAR을 제거해 해결했다.
- opt-in 디버그 리소스, 로컬 시나리오 선택 및 ADB reverse 사용법을 [기기 테스트 절차](MOCK_SERVER.md)에 기록했다.
- 자동 검사 34건 통과. Debug/Release 빌드 성공, Lint 경고 10건. 상세 결과와 미검증 범위는 [검증 기록](TEST_REPORT.md)을 따른다.

## 2026-12-08 · STEP 5.1 · 운영용 백엔드 기초

- 저장소 루트의 `backend/`에 독립 npm 패키지, 환경 설정 예시, TypeScript 소스와 HTTP 테스트를 추가했다. 상태 조회와 고정 한국어 답변 API를 제공한다. JSON 본문 검증과 공통 오류 응답을 적용했다.
- README에 개발·배포 실행 명령과 HTTPS 프록시 연결 절차를 추가하고 API_SPEC, ARCHITECTURE, DECISIONS, TASKS, TEST_REPORT를 갱신했다.
- Node.js 24·26 빌드 및 HTTP 테스트 통과. Windows에서 컴파일된 서버를 실행해 두 API를 호출했다. 다음 검증 대상은 새 서버에 연결한 실기기의 발화·재생이다.

## 2026-12-08 · STEP 5.2 · 실기기 HTTPS 통합 검증

- 사용자가 승인한 임시 HTTPS 터널을 별도 Express 프로세스에 연결하고 일반 Debug 앱을 실기기에 설치했다.
- HTTPS 상태 조회, 한국어 발화·답변 재생, 서버 중단 시 HTTP 502 안내, 복구 후 같은 질문 재시도를 확인했다. [테스트 보고서](TEST_REPORT.md)에 관측 결과를 기록하고 [작업 목록](TASKS.md)을 완료로 갱신했다.
- 임시 공개 주소를 제거하고 테스트 전 APK를 복구했다. 기존 3000번 개발 서버는 정상이다.

## 2026-12-09 · BUILD-01 · Windows 한글 경로 빌드 복구

- Android Studio에서 `com.android.application` 적용 시 프로젝트 경로에 한글이 있어 구성이 중단되는 현상을 재현했다. 프로젝트 `gradle.properties`에 `android.overridePathCheck=true`를 추가한 뒤 같은 경로에서 Gradle 동기화가 성공했다.
- Windows에서 비ASCII 경로로 열면 앱 빌드 출력을 Gradle 사용자 홈의 `local-builds/health-assistant/<체크아웃 ID>/app`에 둔다. APK는 그 아래 `outputs/apk`에서 확인할 수 있다. Mock 서버의 실행 인수와 시나리오 파일은 기존 `app/build/voice-mock` 경로를 사용한다.

## STEP 5.3 · OpenAI Responses API

- 공식 SDK 7.71.0을 백엔드에 고정했다. 기존 서비스·컨트롤러 구조에 유료 모드를 추가하고 테스트에서는 SDK의 전송 함수를 교체한다. 요청별 사용량과 오류 유형만 일반 로그에 기록하며 질문과 답변은 저장하지 않는다.
- 개발 기본값은 비활성이다. 실제 호출에는 개발 서버의 루프백 바인딩, 독립 개발 토큰, 분·일·동시 한도를 적용한다. Android JSON 계약 및 64 KiB 경계를 유지한다.
- [검증 결과](TEST_REPORT.md)와 [설정 방법](../README.md)을 갱신했다. 실제 유료 호출은 STEP 5.4에 남겨 두었다.

## 2026-12-09 · STEP 5.4 · 실제 OpenAI 호출 검증

- 로컬 백엔드에서 합성 질문 5건을 순차 전송했다. 재시도 없이 5건 모두 한국어 답변을 받았으며 총 사용량은 1,723토큰이었다.
- 약물 답변이 약 이름 확인 전에 복용 시점을 제시했다. 문항별 평가와 음성 재생 검증의 한계를 [테스트 보고서](TEST_REPORT.md)에 기록했다.
