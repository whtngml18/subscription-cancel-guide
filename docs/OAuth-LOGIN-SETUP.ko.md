# Google 로그인 설정

Google 로그인은 Spring Security OAuth2 Client의 서버 측 Authorization Code 흐름을 사용합니다. 앱은 `openid`, `profile`, `email`만 요청하고, Google 비밀번호는 앱에 전달되거나 저장되지 않습니다.

## Google Cloud에서 할 일

1. Google Cloud Console에서 프로젝트를 만들거나 기존 개발 프로젝트를 선택합니다.
2. Google Auth Platform의 브랜딩·대상 사용자·데이터 액세스를 설정합니다. 테스트 단계라면 대상 사용자를 외부 테스트로 두고 로그인할 Google 계정을 테스트 사용자에 추가합니다.
3. 클라이언트 만들기에서 애플리케이션 유형을 **웹 애플리케이션**으로 선택합니다.
4. 승인된 리디렉션 URI에 현재 로컬 개발 주소를 그대로 추가합니다.

```text
http://localhost:8084/login/oauth2/code/google
```

포트나 호스트를 바꾸면 Google Cloud에도 바뀐 URI를 등록해야 합니다. 스킴·호스트·포트·경로는 요청 주소와 정확히 같아야 합니다. 배포에서는 HTTPS 도메인의 콜백 주소를 별도로 등록합니다.

## 앱에 자격 증명 전달

저장소 루트의 `local-secrets.example.yaml`을 `local-secrets.yaml`로 복사하고 두 Google 값을 채웁니다. 예시 파일에는 실제 값이 없고, 실제 파일은 `.gitignore`에 들어 있어 Git에 추가되지 않습니다. 자격 증명을 채팅이나 커밋에 붙여 넣지 마세요. 실제 값 입력 후 앱을 완전히 다시 시작합니다.

```yaml
GOOGLE_CLIENT_ID: "Google Cloud의 클라이언트 ID"
GOOGLE_CLIENT_SECRET: "Google Cloud의 클라이언트 보안 비밀번호"
```

`local-secrets.yaml`은 `local-test` 프로필에서만 읽습니다. 앱은 두 값이 모두 있을 때 로그인 화면에 Google 버튼을 표시합니다. 로그인 시작 주소는 `/oauth2/authorization/google`이며 성공 콜백은 위에서 등록한 주소입니다.

## 화면에서 확인할 흐름

1. `http://localhost:8084/login`에 Google 로그인 버튼이 표시되는지 확인합니다.
2. 테스트 사용자 계정으로 Google 동의 화면을 통과합니다.
3. 첫 로그인은 `/my/onboarding`으로 이동하고, 기존 사용자는 원래 요청한 `/my/**` 화면으로 돌아갑니다.
4. `/my/account`에서 로그인 제공자가 Google로 보이는지 확인합니다.

`redirect_uri_mismatch`가 나오면 앱 요청 주소와 Google Cloud의 URI가 완전히 같은지 확인합니다. OAuth 동의 화면이 테스트 상태면 테스트 사용자 목록에 해당 계정을 추가했는지 확인합니다.

## 계정 처리

계정은 `Google + Google의 고유 사용자 ID(sub)`로 식별합니다. 이메일 주소가 같더라도 다른 로그인 제공자 계정을 자동으로 합치지 않습니다. 수신 알림 이메일은 로그인 이메일과 별도로 저장합니다.
