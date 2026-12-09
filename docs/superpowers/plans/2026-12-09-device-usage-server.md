# 기기 사용량 받기 서버 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 기기가 연결 코드로 토큰을 받아 하루 단위 사용량을 보내고, 사용자는 사용 기록 화면에서 최근 30일 값을 본다.

**Architecture:** 새 패키지 `device`가 엔티티 밖의 로직(해시, 연결, 사용량 저장)을 맡는다. 엔티티는 `domain`, 저장소는 `repository`. `/api/device/**`는 별도 `SecurityFilterChain`(`@Order(1)`)과 `DeviceTokenFilter`로 처리한다.

**Tech Stack:** Spring Boot 4.1, Spring Security, JPA(H2/MySQL), Thymeleaf, Jackson 3, JUnit 5 + MockMvc.

**Spec:** `docs/superpowers/specs/2026-12-09-device-usage-server-design.md`

## Global Constraints

- enum 칸은 `@Enumerated(STRING)` + `@JdbcTypeCode(SqlTypes.VARCHAR)` + `length = 20`.
- 코드: 6자리 숫자, 10분, 5번 실패 폐기, 한 번 쓰면 삭제, 사용자당 하나. 토큰: 32바이트 무작위 base64url. 둘 다 SHA-256 해시(hex)만 저장, 비교는 `MessageDigest.isEqual`.
- `usage` 항목 검사는 설계 4장 그대로(최근 7일·미래 금지·분 0~1440·횟수 0~10000·둘 다 없으면 버림·내 진행 중 구독의 식별자만·최대 200항목은 400).
- 출처 ↔ 식별자 종류 표는 설계 4장 그대로.
- pair 실패 응답: 400 `{"error":"연결 코드가 맞지 않거나 시간이 지났어요."}`. 토큰 없음·해제: 401 `{"error":"기기 연결이 필요해요."}`. pair는 IP당 1시간 10번(기존 `AiPreviewRateLimiter`와 같은 방식의 별도 빈 `DevicePairRateLimiter`), 넘으면 429 `{"error":"잠시 뒤 다시 시도해 주세요."}`.
- 화면 문구는 설계 3·6장 그대로.
- 로그·응답에 원문 코드·토큰·받은 값 내용을 남기지 않는다.
- 커밋은 `git add` 파일을 하나씩. 역슬래시가 든 파일은 Write/Edit 도구로. 커밋 메시지 끝에 `(#107)`. 테스트: `.\gradlew.bat test --offline --no-daemon`.

## Review Focus

1. 다른 사용자의 구독 식별자로 사용량을 보냄 → 저장되지 않고 `ignored`. (Task 4 `ignoresOtherUsersIdentifier`)
2. 해제한 토큰으로 요청 → 401, 그 뒤 새 연결은 됨. (Task 4 `revokedTokenIs401`)
3. 화면 체인의 CSRF·로그인 보호가 새 체인 때문에 풀리지 않음(`/my/devices` POST에 CSRF 없으면 403). (Task 3 `devicePagesNeedCsrfAndLogin`)
4. 같은 구독에 앱 패키지와 도메인 값이 같은 날 함께 옴 → 합쳐 한 줄. (Task 4 `mergesIdentifiersOfSameSubscription`)
5. 해지(비활성)한 구독의 식별자 → 목록에 없고 사용량도 버림. (Task 4 `inactiveSubscriptionIgnored`)

---

### Task 1: 엔티티와 해시

**Files:** Create `domain/ServiceIdentifier.java`, `domain/IdentifierKind.java`, `domain/DeviceSource.java`, `domain/DeviceLinkCode.java`, `domain/DeviceToken.java`, `domain/DailyUsage.java`, 저장소 4개, `device/DeviceSecrets.java`. Test `device/DeviceSecretsTest.java`.

**Interfaces (Produces):**
- `enum IdentifierKind { ANDROID_PACKAGE, IOS_APP_NAME, WEB_DOMAIN, WINDOWS_PROCESS, MAC_BUNDLE_ID }` + `label()`(안드로이드 앱, 아이폰 앱 이름, 웹 사이트, 윈도우 프로그램, 맥 앱) + `static String normalize(IdentifierKind, String)`(공백 제거, WEB_DOMAIN은 소문자·`http(s)://`·`www.`·끝 `/` 제거).
- `enum DeviceSource { ANDROID, BROWSER, IOS_SHORTCUT, WINDOWS, MAC }` + `label()`(안드로이드 앱, 브라우저 확장, 아이폰 단축어, 윈도우 프로그램, 맥 앱) + `Set<IdentifierKind> kinds()`(설계 4장 표).
- `DeviceSecrets`: `static String newCode()`(6자리, `SecureRandom`), `static String newToken()`, `static String hash(String)`(SHA-256 hex), `static boolean matches(String raw, String hash)`.
- 저장소: `ServiceIdentifierRepository`(`findAllBySubscription_IdOrderByKindAscValueAsc`, `findByKindAndValue`, `findAllByKindIn...` 필요한 것), `DeviceLinkCodeRepository`(`findByOwner`, `deleteByOwner`), `DeviceTokenRepository`(`findByTokenHashAndRevokedAtIsNull`, `findAllByOwnerOrderByCreatedAtDesc`), `DailyUsageRepository`(`findByUserSubscriptionAndDateAndSource`, `findAllByUserSubscriptionAndDateGreaterThanEqualOrderByDateAsc`, `deleteByUserSubscription_OwnerAndSource`).
- `GuideAdminService.deleteSubscription`이 그 서비스의 식별자도 지운다.

- [ ] 테스트(`DeviceSecretsTest`): 코드 6자리 숫자, 토큰 43자 이상·두 번 다름, `matches`가 맞는/틀린 원문을 가림, `IdentifierKind.normalize(WEB_DOMAIN, " https://www.Netflix.com/ ") == "netflix.com"`, `DeviceSource.ANDROID.kinds() == {ANDROID_PACKAGE}`, `WINDOWS.kinds() == {WINDOWS_PROCESS, WEB_DOMAIN}`.
- [ ] 실패 확인 → 구현 → 통과 → 전체 → 커밋 `feat: device usage entities and secrets (#107)`

### Task 2: 관리자 서비스 식별자

**Files:** Create `controller/AdminIdentifierController.java`, `service/ServiceIdentifierService.java`, `templates/admin/identifiers.html`. Modify `templates/admin/subscription-form.html`(링크). Test `web/AdminIdentifierTest.java`.

- `GET/POST /admin/guides/{id}/identifiers`(추가: `kind`, `value`), `POST .../{identifierId}/delete`. 문구: "식별자를 추가했어요.", "식별자를 지웠어요.", "이미 다른 서비스에 등록된 값이에요.", "값을 입력해 주세요."(빈 값·200자 초과도 이 문구로).
- [ ] 테스트: 추가 후 정규화된 값이 목록에, 같은 값 두 번째(다른 서비스) 거절, 다른 서비스의 식별자 삭제 404, 서비스 수정 화면에 링크, 서비스 삭제 시 식별자도 삭제.
- [ ] 실패 확인 → 구현 → 통과 → 전체 → 커밋 `feat: admin service identifiers (#107)`

### Task 3: 연결된 기기 화면과 연결 코드

**Files:** Create `device/DeviceLinkService.java`, `controller/UserDeviceController.java`, `templates/my-devices.html`. Modify `templates/my-account.html`(링크). Test `web/UserDeviceTest.java`.

**Interfaces:** `DeviceLinkService.issueCode(AppUser) -> IssuedCode(String code, LocalDateTime expiresAt)`, `Optional<String> pair(String code, DeviceSource, String deviceName)`(성공 시 원문 토큰), `List<DeviceToken> devices(AppUser)`, `void revoke(AppUser, Long tokenId, boolean deleteUsage)`(남의 것 404), `void revokeToken(DeviceToken)`.

- `GET /my/devices`, `POST /my/devices/link-code`(`agree=true` 없으면 flash error "수집 항목에 동의해 주세요."), `POST /my/devices/{id}/revoke`(`deleteUsage`). 코드는 flash로 한 번만 보여 준다.
- [ ] 테스트(서비스 단위 + MockMvc, OAuth 사용자는 기존 내 구독 테스트의 방식을 따른다): 코드 6자리·10분, 틀린 코드 5번이면 맞는 코드도 거절, 성공하면 코드 삭제, 새 코드가 이전 코드 무효화, 만료 코드 거절, 동의 없이 발급 안 됨, `devicePagesNeedCsrfAndLogin`(로그인 없으면 로그인 화면, CSRF 없는 POST 403), 남의 기기 해제 404, 해제 + 기록 삭제.
- [ ] 실패 확인 → 구현 → 통과 → 전체 → 커밋 `feat: device link codes and connected devices page (#107)`

### Task 4: 기기 API와 보안 체인

**Files:** Create `config/DeviceApiSecurityConfig.java`, `device/DeviceTokenFilter.java`, `device/DevicePairRateLimiter.java`, `device/DeviceUsageService.java`, `controller/DeviceApiController.java`, dto 레코드(`device` 패키지 안). Test `web/DeviceApiTest.java`.

**Interfaces:** `DeviceUsageService.identifiers(DeviceToken) -> List<IdentifierView(kind, value, serviceName)>`, `UsageResult save(DeviceToken, List<UsageItem>)`(`record UsageResult(int saved, int ignored)`), `List<DailyUsage> recent(UserSubscription, int days)`.

- 보안: `securityMatcher("/api/device/**")`, stateless, csrf 끔, `pair`만 permitAll, 나머지는 필터가 붙인 인증 필요, 실패는 401 JSON.
- [ ] 테스트: `pairReturnsToken`, `wrongCodeIs400`, `pairIsRateLimited`, `identifiersOnlyMineAndKinds`, `savesAndOverwritesSameDay`, `validatesItems`(8일 전·내일·1441분·둘 다 없음 → ignored), `tooManyItemsIs400`, `ignoresOtherUsersIdentifier`, `mergesIdentifiersOfSameSubscription`, `inactiveSubscriptionIgnored`, `bodyTokenWorksForUsage`, `revokedTokenIs401`, `deleteRevokes`.
- [ ] 실패 확인 → 구현 → 통과 → 전체 → 커밋 `feat: device API with token security chain (#107)`

### Task 5: 사용 기록 화면

**Files:** Modify `controller/UserSubscriptionController.java`(`usageHistory`), `templates/subscription-usage.html`. Create `device/UsageSummary.java`. Test `web/DeviceUsageDisplayTest.java`.

- `UsageSummary.of(List<DailyUsage>)`: 사용한 날 수(어느 출처든 분>0 또는 횟수>0인 날), 분 합(null 제외, 하나도 없으면 null), 횟수 합, 출처별 줄.
- [ ] 테스트: 요약 계산(분 없는 출처, 같은 날 두 출처는 하루), 화면에 "사용한 날 2일"·출처 이름, 기록 없을 때 안내 문구.
- [ ] 실패 확인 → 구현 → 통과 → 전체 → 커밋 `feat: show device usage on the usage page (#107)`

### Task 6: 확인·문서·PR

- [ ] curl로 로컬 흐름 대신 MockMvc 통합 테스트로 검증(로컬 서버는 메모리 문제로 쓰지 않음), 화면은 HTML 저장 + Playwright로 1440px·375px.
- [ ] 인계 문서·상위 설계 7장 갱신, 커밋.
- [ ] 브랜치 전체 검토(새 리뷰어) → 중요한 지적 수정 → push·PR(`Closes #107`)·머지·배포 확인(시작 로그, `/my/devices` 로그인 리다이렉트, `POST /api/device/pair` 틀린 코드 400, 토큰 없는 `GET /api/device/identifiers` 401).
