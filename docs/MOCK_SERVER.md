# STEP 4.3 실기기 테스트

## PC에서 서버 시작

Windows PowerShell에서 Android 프로젝트 루트를 열고 아래를 실행한다. Android Studio 설치 경로가 다르면 JDK 경로를 조정한다.

```powershell
$env:JAVA_HOME = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
.\gradlew.bat :app:prepareVoiceMock
& "$env:JAVA_HOME\bin\java.exe" '@app/build/voice-mock/server.args'
```

`Ready`가 나타나면 터미널을 열어 둔다. 서버는 PC 루프백 8443에서만 수신하며 요청 본문을 출력하지 않는다. 서버가 시작될 때마다 전용 CA와 localhost 인증서를 생성한다. 개인키는 메모리에만 존재하고 공개 CA만 app/build/voice-mock/res/raw에 기록한다.

## 스마트폰 연결 및 앱 설치

두 번째 PowerShell 터미널에서 USB 디버깅 또는 같은 Wi-Fi의 무선 디버깅으로 휴대폰을 연결한다. 무선 연결은 Android Studio의 Pair Devices Using Wi-Fi에서 페어링한다. 아래는 연결된 기기가 하나일 때의 명령이다.

```powershell
$env:JAVA_HOME = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
adb devices -l
adb reverse tcp:8443 tcp:8443
.\gradlew.bat -PvoiceMock=true :app:installDebug
```

기기 상태가 `device`인지 확인한다. 이 빌드에서만 주소가 `https://localhost:8443/chat`로 설정된다. ADB reverse가 휴대폰의 localhost를 PC 서버로 연결한다. APK는 해당 호스트에 대해 방금 생성한 CA로 인증서 체인과 호스트 이름을 검증한다. 서버를 재시작하면 공개 CA가 바뀌므로 앱을 다시 빌드·설치한다. 휴대폰 시스템의 인증서 저장소 설정은 필요 없다.

## 시나리오 전환

서버가 생성한 `app/build/voice-mock/scenario.txt`에 아래 값 하나를 저장하면 다음 요청부터 적용된다. PowerShell 예시는 다음과 같다.

```powershell
Set-Content -Encoding ascii app/build/voice-mock/scenario.txt ok
```

| 값 | 관측할 내용 |
|---|---|
| ok | 한국어 답변 ‘테스트 음성 답변입니다.’의 화면 표시와 낭독 |
| 400, 401, 429, 500 | 해당 HTTP 코드 안내. ok로 전환한 뒤 요청 다시 시도 |
| empty, invalid, missing | 응답 읽기 오류, 음성 재생 없음 |
| slow | 헤더 후 본문 50초 지연. 앱 읽기 제한 45초 경과 후 오류 |
| 65535, 65536, 65537 | 정상 JSON 뒤 공백을 더한 바이트 경계. 처음 두 값 성공, 마지막 값 크기 오류 |
| chunked | Content-Length 없이 128 KiB 전송. 크기 오류 |

1. 앱 또는 바로가기에서 말하기를 실행하고 ‘테스트 질문입니다’처럼 합성 문장을 말한다. 권한, 중간 자막, 최종 문장, 분석 중 → 답변 중, 실제 음성을 확인한다.
2. 재생 중단·다시 듣기가 표시된 동일 답변으로 동작하는지 확인한다. slow에서 회전하거나 화면을 종료해 중복 전송·종료 후 재생 여부를 확인한다.
3. 오류 시나리오를 바꿔 반복한다. 연결 실패는 reverse를 제거해 확인하고 같은 매핑을 다시 설정한다. 실제 건강 정보는 입력하지 않는다.
4. 테스트 후 서버 터미널에서 Ctrl+C, 기기에서 `adb reverse --remove tcp:8443`를 실행한다. 일반 디버그 앱은 `-PvoiceMock=true` 없이 다시 설치한다.

기기 모델·OS·런처·음성 엔진·관측 결과는 [테스트 보고서](TEST_REPORT.md)에 기록한다.
