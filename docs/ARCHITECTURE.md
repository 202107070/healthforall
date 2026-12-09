# 시스템 구조

Android 앱은 런처, 시스템 음성 서비스 및 HTTPS API와 통신한다. `backend/`는 독립 npm 프로젝트다. 배포 시 Android → HTTPS 프록시 → 루프백 HTTP Express 서버로 연결한다. 개발 기본값은 고정 한국어 답변이다. 유료 모드는 루프백과 별도 개발 자격 증명을 요구한다. 대화 기록은 저장하지 않는다.

| 백엔드 경로 (`backend/src/`) | 책임 |
|---|---|
| server.ts · config/environment.ts | 환경 검증, 수신 주소와 포트 설정, 서버 시작 |
| app.ts · routes/api.ts | Express 구성, 상태 조회, 채팅 요청 형식·본문 크기 검사 |
| controllers/chat.ts · services/chat.ts | 질문 검증, 고정/AI 서비스 선택, 크기 검증, 사용량 기록 및 JSON 반환 |
| middlewares/paidAccess.ts · services/openai.ts | 유료 요청 접근 검사와 전체 기한, 공식 SDK Responses 호출. 자동 테스트에서 네트워크 전송 함수를 주입한다. |
| middlewares/errors.ts | 검증·파싱·서버 오류의 공통 JSON 응답 |

| 컴포넌트 | 책임 |
|---|---|
| MainActivity | Compose 홈, 말하기 버튼, 런처의 고정 지원 확인 및 고정 요청 |
| shortcuts.xml · AndroidManifest.xml | 앱 아이콘 길게 누르기 메뉴와 대상 화면 연결, 마이크·인터넷 권한과 음성 서비스 조회 선언 |
| VoiceActivity | 권한 요청·설정 복귀, 한국어 SpeechRecognizer와 TTS 제어, 상태·자막·답변 표시 |
| VoiceViewModel | 화면 상태와 마지막 질문·답변, 코루틴 기반 HTTPS 요청 및 오류·재시도 처리 |

1. 고정 아이콘, 정적 메뉴 또는 홈의 말하기 버튼이 VoiceActivity를 연다.
2. 전면 상태에서 권한과 잠금 상태를 확인한다. 인식 서비스가 제공하는 중간 결과로 자막을 갱신하고 최종 문장만 제출한다. 종료·취소 시 인식기를 해제한다.
3. 대기 → 듣는 중 → 분석 중 → 답변 중으로 진행한다. 실패하면 오류 안내를 표시한다. 서버 주소가 비어 있으면 전사를 유지한 채 설정 안내를 표시한다.
4. 응답을 화면에 표시하고 한국어로 재생한다. 중단·다시 듣기는 기존 답변을 사용한다. 화면 이탈 시 재생을 중단하고 Activity 종료 시 TTS를 해제한다.

권한 설정을 열기 전에 InSettings를 저장하고 Activity Result가 도착하면 실제 권한을 다시 조회한다. 시작 대기는 전면에서 한 번 소비한다. TTS 초기화 결과는 생성자가 끝난 뒤 메인 큐에서 처리하며 종료된 화면의 엔진에는 접근하지 않는다.

서버 경계에서의 규격은 [API 명세](API_SPEC.md), 영속화 상태는 [DB 문서](DATABASE.md)를 참조한다.

VoiceViewModel은 최종 문장을 ChatClient에 전달하고 표시·재생 상태를 소유한다. ChatClient는 HttpsURLConnection 설정과 연결 해제를, ChatReply는 제한된 본문 읽기와 JSON 검사를 담당한다. JVM 테스트는 전용 CA를 신뢰하는 개별 연결로 이 경로를 호출한다. 기기용 테스트 주소와 도메인 한정 CA는 voiceMock을 선택한 debug 소스 세트에서만 제공한다. [실행 절차](MOCK_SERVER.md)
