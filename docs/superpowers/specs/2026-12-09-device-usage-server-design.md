# 기기 사용량 받기 서버 설계 (맞춤 알림 1단계, 이슈 #107)

상위 설계: `2026-12-08-personalized-insight-alerts-design.md` 5·6·7장(1단계), `2026-12-07-android-usage-sync-design.md`(#64) 3·5장.
이 문서는 1단계 서버만 다룬다. 판단 규칙·알림(2단계), 안드로이드 앱(3단계), 브라우저 확장(4단계)은 다음 이슈다.

## 1. 목적

기기(안드로이드 앱, 브라우저 확장, 아이폰 단축어, PC 프로그램)가 **같은 형식으로** 하루 단위 사용량을 서버에 보내고, 사용자는 내 구독의 사용 기록 화면에서 그 값을 본다. 앱이 아직 없어도 API를 curl로 시험할 수 있게 한다.

결정(2026-12-09, 사용자가 진행을 맡김 — 상위 설계에서 정한 것을 따르고 남은 선택은 아래 기본값으로 정함):
- 대표 지표는 **사용한 날 수**, 사용 시간(분)은 출처가 줄 때 함께 보여 준다(아이폰 단축어는 분이 없다). 실행 횟수는 보조.
- 서비스 ↔ 식별자(앱 패키지·도메인 등)는 **관리자가 직접 입력**한다.
- 13개월 보관 후 월 합계만 남기기, 기기 목록(5.2), 측정 범위 계산은 2단계에서 한다.
- 내 구독 목록의 "거의 쓰지 않았어요" 표시는 근거 조건(3.0)과 함께 2단계에서 한다.

## 2. 데이터

| 이름 | 칸 | 설명 |
|---|---|---|
| `ServiceIdentifier` | subscription, kind(`ANDROID_PACKAGE`/`IOS_APP_NAME`/`WEB_DOMAIN`/`WINDOWS_PROCESS`/`MAC_BUNDLE_ID`), value(최대 200자) | (kind, value) 유일. 예: 넷플릭스 ↔ `com.netflix.mediaclient`, `netflix.com`. 서비스를 지우면 함께 지움 |
| `DeviceLinkCode` | owner, codeHash, expiresAt, attempts | 8자리 코드(헷갈리는 0·O·1·I·L·U를 뺀 대문자·숫자 30글자, 약 6,500억 가지), SHA-256 해시만 저장, 10분, 쓰면 삭제. 틀린 코드는 누구의 코드인지 알 수 없어 코드별 실패 횟수는 세지 않고, 연결 시도를 IP당 1시간 10번(IPv6는 /64 단위) + IP와 상관없이 10분에 실패 200번으로 막는다 — 구현·보안 검토 중 결정 2026-12-10. `attempts` 칸은 남아 있지만 쓰지 않는다 사용자당 하나(새로 받으면 이전 것 삭제) |
| `DeviceToken` | owner, source(`ANDROID`/`BROWSER`/`IOS_SHORTCUT`/`WINDOWS`/`MAC`), tokenHash, deviceName(최대 50자), createdAt, lastSeenAt, revokedAt | 무작위 32바이트 토큰(base64url), SHA-256 해시만 저장 |
| `DailyUsage` | userSubscription, date, source, usedMinutes(null 허용), launches(null 허용), updatedAt | (userSubscription, date, source) 유일, 같은 날 값은 덮어씀 |

enum 칸은 `@JdbcTypeCode(SqlTypes.VARCHAR)` + `length = 20`(인계 문서 주의점). 새 표는 `ddl-auto: update`가 만든다.

## 3. 연결 흐름

1. 웹 **내 정보 > 연결된 기기**(`/my/devices`)에서 수집 항목 안내를 읽고 "동의하고 연결 코드 받기" → 8자리 코드와 남은 시간(10분)을 보여 준다.
2. 기기에서 `POST /api/device/pair {code, source, deviceName}` → `{token}`. 코드는 한 번 쓰면 사라진다.
3. 기기는 `GET /api/device/identifiers`로 수집 대상을 받고, 하루에 한 번 `POST /api/device/usage`로 지난 7일 값을 보낸다.
4. 해제: 웹 `POST /my/devices/{id}/revoke`(체크하면 그 기기 출처의 사용 기록도 삭제) 또는 기기 `DELETE /api/device`.

수집 항목 안내 문구: "등록한 구독 서비스의 앱·사이트를 날짜별로 몇 분, 몇 번 썼는지만 받아요. 다른 앱 목록, 보고 있는 내용, 시각별 기록은 받지 않아요. 연결은 언제든 해제할 수 있고, 해제할 때 받은 기록을 지울 수 있어요."

## 4. API (`/api/device/**`)

| 요청 | 인증 | 내용 |
|---|---|---|
| `POST /api/device/pair` `{code, source, deviceName}` | 없음, IP당 1시간 10번 | 맞으면 201 `{token}`. 틀리면 400 `{"error":"연결 코드가 맞지 않거나 시간이 지났어요."}`(전체 실패 횟수 +1) |
| `GET /api/device/identifiers` | 토큰 | 내 진행 중 구독의 서비스 식별자 중 그 기기 출처가 쓰는 종류만 `[{kind, value, serviceName}]` |
| `POST /api/device/usage` `{token?, items:[{kind, value, date, usedMinutes?, launches?}]}` | 토큰(헤더 또는 본문) | 저장 결과 `{saved, ignored}` |
| `DELETE /api/device` | 토큰 | 연결 해제 204 |

- 토큰: `Authorization: Bearer <token>`. 아이폰 단축어는 헤더를 쓰기 어려워 `usage`만 본문 `token`도 받는다(HTTPS 필수).
- 출처 ↔ 식별자 종류: ANDROID→`ANDROID_PACKAGE`, BROWSER→`WEB_DOMAIN`, IOS_SHORTCUT→`IOS_APP_NAME`, WINDOWS→`WINDOWS_PROCESS`(+`WEB_DOMAIN`), MAC→`MAC_BUNDLE_ID`(+`WEB_DOMAIN`).
- `usage` 검사(항목마다, 틀리면 그 항목만 버리고 `ignored`로 셈): 날짜는 오늘(Asia/Seoul) 포함 최근 7일, 미래 금지; usedMinutes 0~1440; launches 0~10000; 둘 다 없으면 버림; 식별자가 내 진행 중 구독의 것이 아니면 버림; 한 번에 최대 200항목(넘으면 400). 출처는 토큰의 출처를 쓴다. 같은 구독·날짜에 식별자가 여러 개 오면(앱+도메인) 분·횟수를 더한다.
- 저장 뒤 토큰의 `lastSeenAt`을 갱신한다.

## 5. 보안

- `/api/device/**`는 기존 화면 체인과 **분리된 `SecurityFilterChain`(`@Order(1)`)**: 세션 없음(stateless), CSRF 끔, 토큰 필터가 `DeviceToken`을 찾아 요청 속성에 둔다. `pair`만 토큰 없이 허용, 나머지는 토큰 없거나 해제됐으면 401 JSON.
- 코드·토큰 비교는 해시끼리 `MessageDigest.isEqual`로 한다. 원문은 저장·로그하지 않는다.
- 응답과 로그에 다른 사용자 정보나 받은 값 내용을 남기지 않는다(개수만).

## 6. 화면

- **내 정보 > 연결된 기기** (`/my/devices`, 내 정보 화면에서 링크): 기기 이름·출처·연결한 때·마지막 전송, [연결 해제](사용 기록도 지우기 체크), 수집 안내 + [동의하고 연결 코드 받기], 받은 코드와 만료 시각.
- **관리자 서비스 식별자** (`/admin/guides/{id}/identifiers`, 서비스 수정 화면에서 링크): 목록·추가(종류·값)·삭제. 값은 앞뒤 공백을 지우고, 도메인은 소문자·`https://`·`www.`·끝 `/`를 뗀다. 이미 다른 서비스에 있으면 "이미 다른 서비스에 등록된 값이에요."
- **사용 기록** (`/my/subscriptions/{id}/usage`): "기기에서 받은 사용 기록 (최근 30일)" — 사용한 날 N일, 사용 시간 합(받은 출처가 있을 때), 실행 횟수 합, 출처별 줄. 받은 값이 없으면 "아직 연결된 기기에서 받은 기록이 없어요. 내 정보 > 연결된 기기에서 연결할 수 있어요."

## 7. 테스트

- 해시·코드: 8자리(헷갈리는 글자 제외), 만료, 한 번 쓰면 사라짐, 새 코드가 이전 코드를 지움, IP·전체 실패 횟수 제한.
- API: 연결 성공·실패·IP 제한, 토큰 없음·해제 401, 식별자 목록이 출처 종류·내 구독만, usage 검사(날짜 범위·미래·분 범위·남의 식별자·둘 다 없음·200개 초과), 같은 날 덮어쓰기, 앱+도메인 합치기, 본문 토큰(아이폰), 해제 후 401.
- 웹: 연결된 기기 화면(동의 없이 코드 못 받음, 남의 기기 해제 404, 기록 지우기 선택), 관리자 식별자(정규화·중복·삭제), 사용 기록 화면 요약.
- 기존 화면 체인(CSRF, 로그인)이 그대로인지.

## 8. 하지 않는 것

판단 규칙·알림·기기 목록·측정 범위(2단계), 상담 화면(2b), 안드로이드 앱(3단계), 브라우저 확장(4단계), 아이폰 단축어(사용자에게 아이폰 없음, 후속), 13개월 보관 정리.
