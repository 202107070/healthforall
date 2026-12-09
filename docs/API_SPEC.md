# 음성 질문 API

**구현 범위** STEP 5.2에서 고정 응답의 실기기 HTTPS 연동을 확인했다. STEP 5.3에서는 같은 JSON 계약으로 OpenAI 서비스와 SDK 모의 테스트를 구현했다. 실제 OpenAI 호출은 STEP 5.4 검증 대상이다. 설정은 [README](../README.md)를 따른다.

| 항목 | 클라이언트 계약 |
|---|---|
| Endpoint / Method | 설정한 전체 HTTPS URL에 POST. 합의한 경로는 `/chat`. 앱은 경로를 덧붙이지 않는다. |
| 본문 | UTF-8, `application/json`. 최종 인식 결과를 앞뒤 공백 제거 후 `{"text":"안녕하세요"}`로 보낸다. |
| 성공 | HTTP 2xx 및 `{"answer":"안녕하세요. 무엇을 도와드릴까요?"}`. answer는 비어 있지 않은 문자열이어야 한다. |
| 인증 | 기본 고정 응답은 익명이다. 기존 앱은 인증 헤더를 보내지 않는다. 유료 모드는 승인된 개발 도구의 Bearer 자격 증명이 필요하다. |
| 응답 상한 | 전송 헤더와 관계없이 스트림에서 읽은 JSON 본문을 64 KiB(65,536바이트)로 제한한다. 음성으로 읽을 단문과 UTF-8 한국어·JSON을 수용하고 메모리 사용량을 제한하기 위한 앱 정책이다. 초과 시 스트림을 닫고 오류를 표시한다. |
| 시간 제한 | 연결 15초, 읽기 45초. 리디렉션 자동 추적 해제. |

주소 미설정·빈 질문은 전송 전에 오류로 표시한다. 3xx·4xx·5xx 및 네트워크 오류는 요청 실패로 처리하고 수동 재시도를 제공한다. JSON 오류나 누락된 답변은 응답 읽기 오류로 표시한다.

### Express 백엔드

| 경로 | 정상 결과 | 입력 |
|---|---|---|
| GET /health | 200 `{"status":"ok"}` | 본문 없음. 프로세스 응답 확인용 |
| POST /chat | 200 `{"answer":"안녕하세요. 건강 비서 서버에 연결되었습니다."}` | UTF-8 JSON 객체의 `text`가 앞뒤 공백을 제외한 비어 있지 않은 문자열 |

요청 JSON 전체는 16 KiB(16,384바이트)까지 허용한다. 짧은 음성 전사를 위한 서버 입력 한도다. 압축 요청은 지원하지 않는다. 오류 본문은 `{"error":{"code":"INVALID_REQUEST"}}` 형식이며 질문을 포함하지 않는다.

| HTTP | code | 조건 |
|---|---|---|
| 400 | INVALID_REQUEST | JSON 파싱 실패, text 누락·타입 오류·공백 |
| 404 | NOT_FOUND | 등록되지 않은 경로 또는 메서드 |
| 413 | PAYLOAD_TOO_LARGE | 요청 본문 상한 초과 |
| 415 | UNSUPPORTED_MEDIA_TYPE | Content-Type 또는 인코딩 미지원 |
| 500 | INTERNAL_ERROR | 예기치 않은 서버 오류 |

### STEP 5.3 유료 개발 모드

요청과 성공 JSON은 동일하며 유료 모드는 앞뒤 공백을 제거한 질문을 유니코드 코드 포인트 2,000개로 제한한다. 서버는 JSON 직렬화 후 65,536바이트까지 허용한다. 사용량은 서버 로그에만 기록한다. 루프백에서도 개발 자격 증명이 없는 호출은 거절한다.

| HTTP | 오류 코드 |
|---|---|
| 403 / 413 | DEVELOPMENT_ACCESS_REQUIRED / INPUT_TOO_LONG |
| 429 | DEVELOPMENT_LIMIT, AI_RATE_LIMIT |
| 502 | AI_AUTH, AI_MODEL_UNAVAILABLE, AI_CONNECTION, AI_UPSTREAM, AI_INCOMPLETE, AI_EMPTY, AI_REPLY_TOO_LARGE |
| 503 / 504 | AI_QUOTA / AI_TIMEOUT |

오류는 기존 `{"error":{"code":"…"}}` 형식을 사용한다. 클라이언트의 연결 제한은 15초, 읽기 제한은 45초다. 서버는 유료 요청 접근 승인부터 본문 읽기와 SDK 재시도를 포함해 기본 30초 기한을 적용한다.

### 테스트 서버

[기기용 HTTPS 서버](MOCK_SERVER.md)는 같은 POST /chat 계약으로 합성 답변을 제공한다. 상태 코드·빈 응답·JSON 오류와 응답 크기는 서버의 로컬 시나리오 파일에서 전환한다. 앱 요청에 테스트 전용 필드는 추가하지 않는다.
