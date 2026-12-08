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
