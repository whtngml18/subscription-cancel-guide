# 서비스 화면 모음 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 관리자가 확인한 단계 그림을 서비스별 화면 모음에 저장하고, 편집기 "모음에서 불러오기"와 [그림 만들기]에서 다시 쓴다.

**Architecture:** 새 엔티티 `ServiceScreen`(서비스 + 기기 틀 + 화면 이름이 유일)과 `ServiceScreenService`가 저장·비교·삭제·맞추기를 맡는다. 누를 곳 옮기기는 `ScreenSpec.retarget` 한 곳에 둔다. 관리자 화면은 기존 `AdminGuideController`·`step-form.html`·`subscription-form.html`·`step-spec-editor.js`를 넓히고, [그림 만들기]는 `SubmissionService.withScreens`의 우선순위에 모음을 끼운다.

**Tech Stack:** Spring Boot 4.1, Spring Data JPA(Hibernate 6, H2 테스트 / MySQL 운영), Thymeleaf, Jackson 3, 바닐라 JS, JUnit 5 + MockMvc.

**Spec:** `docs/superpowers/specs/2026-12-09-service-screen-collection-design.md`

## Global Constraints

- 모음에는 관리자가 버튼으로 고를 때만 저장한다. 승인할 때 자동 저장하지 않는다.
- 모음은 AI 요청(`StepParser.parse`)에 넣지 않는다. 서버가 이름으로 맞춰 쓴다.
- 같은 화면 = 서비스 + 기기 틀(`ScreenSpec.Frame`) + 화면 이름(명세 `header.title`). `frame` 칸은 `@JdbcTypeCode(SqlTypes.VARCHAR)` + `length = 20`.
- `specJson`은 최대 4000자, `name`은 최대 50자. 날짜는 `LocalDate.now(ZoneId.of("Asia/Seoul"))`.
- 누를 곳 옮기기는 이름이 **똑같을 때만**(앞뒤 공백 무시). 찾는 순서: 위쪽 버튼 → 부품 → 탭 → 팝업 버튼.
- [그림 만들기] 우선순위: 단계 캡처 AI 명세(3b 규칙) > 모음 > `ScreenSpec.fromStep`.
- 한국어 문구: "화면 모음에 저장했어요.", "같은 이름의 화면이 이미 모음에 있어요. 두 그림을 비교해 보세요.", "모음 그림을 바꿨어요.", "화면 모음에서 지웠어요.", 버튼 옆 안내 "단계를 먼저 저장한 그림이 들어가요".
- 커밋할 때 `git add`에 파일을 하나씩 적는다. CSS·JS를 바꾸면 `fragments/layout.html`의 `compact-pages.css(v=…)`, 화면 스크립트 `?v=`, `service-worker.js` `CACHE_NAME`(지금 v42)을 올린다.
- 테스트: `.\gradlew.bat test --offline --no-daemon`.

## Review Focus

1. 같은 화면 이름이 안드로이드·아이폰 두 틀로 있을 때 — 서로 덮어쓰지 않고, [그림 만들기]는 제보 기기 틀의 것만 쓴다. (Task 2 `keepsFramesSeparate`, Task 4 `collectionNeedsSameFrame`)
2. 다른 서비스의 화면 번호로 불러오기·삭제 — 404. (Task 3 `otherServiceScreenIs404`)
3. 저장된 모음 JSON이 나중에 검사에 걸림 — 목록·맞추기에서 건너뛰고 오류 없이 화면이 열린다. (Task 2 `brokenStoredSpecIsSkipped`)
4. 누를 버튼 이름이 부품과 탭에 둘 다 있음 — 정해진 순서의 첫 번째(부품)만 누를 곳. (Task 1 `retargetPrefersOrder`)
5. 서비스 삭제 — 모음도 지워져 외래 키 오류가 나지 않는다. (Task 2 `deletingServiceDeletesScreens`)

---

### Task 1: `ScreenSpec.retarget`

**Files:**
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/dto/ScreenSpec.java`
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/dto/ScreenSpecTest.java`

**Interfaces:**
- Produces: `public Optional<ScreenSpec> retarget(String target)` — 같은 frame·screenType·header 제목/뒤로가기, 누를 곳만 바뀐 새 명세.

- [ ] **Step 1: Write the failing tests** (`ScreenSpecTest`)
  - `retargetMovesTargetToPart`: 위쪽 버튼 "검색"(target) + 부품 "멤버십 해지" → `retarget(" 멤버십 해지 ")`의 `targetLabel()`이 "멤버십 해지", 위쪽 버튼 "검색"의 `target()`은 false, 결과가 `ScreenSpec.read(x.write())`를 통과.
  - `retargetToActionTabAndDialog`: 위쪽 버튼 "프로필", 탭 "MY", 팝업 버튼 "해지"를 각각 대상으로 → `targetLabel()`이 그 이름, `tabBar().target()`·`dialog().target()`이 맞게 바뀌고 이전 것은 null/false.
  - `retargetPrefersOrder`: 부품 "MY"와 탭 "MY"가 둘 다 있을 때 → 부품이 target, `tabBar().target()`은 null.
  - `retargetMissingNameIsEmpty`: 없는 이름 "구독 취소" → `Optional.empty()`.
- [ ] **Step 2: Run** `.\gradlew.bat test --offline --no-daemon --tests "*ScreenSpecTest"` — Expected: 컴파일 실패(`retarget` 없음).
- [ ] **Step 3: Implement** `retarget` in `ScreenSpec` — 순서대로 첫 번째 일치를 찾고, 모든 `Action`/`Part`의 target을 다시 만들고 `TabBar`·`Dialog`의 target을 일치한 이름 또는 null로 바꾼 새 record를 만든다.
- [ ] **Step 4: Run** the same command — Expected: PASS.
- [ ] **Step 5: Commit** `git add` 위 두 파일, `git commit -m "feat: ScreenSpec.retarget moves the target by exact name (#97)"`

### Task 2: `ServiceScreen` 엔티티와 `ServiceScreenService`

**Files:**
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/domain/ServiceScreen.java`
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/repository/ServiceScreenRepository.java`
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/service/ServiceScreenService.java`
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/service/GuideAdminService.java` (`deleteSubscription`에서 모음 삭제)
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/service/ServiceScreenServiceTest.java` (`@SpringBootTest @Transactional`)

**Interfaces:**
- Consumes: `ScreenSpec.retarget(String)` (Task 1), `GuideAdminService.getStep(Long subscriptionId, Long stepId)`.
- Produces:
  - `ServiceScreen(Subscription subscription, ScreenSpec spec, LocalDate savedAt)` — frame·name을 spec에서 뽑는다. getter `getId()`, `getFrame()`, `getName()`, `getSpecJson()`, `getSavedAt()`, `ScreenSpec getSpec()`(=`readOrNull`), `void replace(ScreenSpec spec, LocalDate savedAt)`. `@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"subscription_id", "frame", "name"}))`.
  - `ServiceScreenRepository`: `Optional<ServiceScreen> findBySubscription_IdAndFrameAndName(Long, ScreenSpec.Frame, String)`, `List<ServiceScreen> findAllBySubscription_IdOrderByFrameAscNameAsc(Long)`, `Optional<ServiceScreen> findByIdAndSubscription_Id(Long, Long)`, `void deleteAllBySubscription_Id(Long)`.
  - `ServiceScreenService`:
    - `record SaveResult(Status status, ScreenSpec existing, ScreenSpec incoming)`, `enum Status { SAVED, SAME, CONFLICT, REPLACED }`
    - `SaveResult saveFromStep(Long subscriptionId, Long stepId, boolean overwrite)` — 단계에 명세가 없으면 `ResponseStatusException(BAD_REQUEST, "이 단계에는 화면 명세 그림이 없어요.")`.
    - `List<ServiceScreen> list(Long subscriptionId)` — `getSpec() != null`인 것만.
    - `void delete(Long subscriptionId, Long screenId)` — 없으면 404.
    - `ScreenSpec forStep(Long subscriptionId, Long screenId, String targetLabel)` — 옮길 수 있으면 옮긴 명세, 아니면 모음 그대로; 없거나 다른 서비스면 404.
    - `Optional<ScreenSpec> match(Long subscriptionId, ScreenSpec.Frame frame, String screenName, String target)` — 같은 틀·이름(strip) 화면의 `retarget(target)`.

- [ ] **Step 1: Write the failing tests** (`ServiceScreenServiceTest`, 넷플릭스 서비스에 명세 있는 단계를 `GuideAdminService.createStep`으로 만들어 쓴다)
  - `savesNewScreen`: `saveFromStep(..., false)` → `SAVED`, `list`에 1개, name = 명세 제목, frame = 명세 틀.
  - `sameSpecIsSame`: 두 번 저장 → 두 번째 `SAME`, 1개, `savedAt`은 오늘(같은 명세면 날짜만 바꾼다).
  - `differentSpecIsConflictUntilOverwrite`: 같은 제목·틀, 부품이 다른 단계 저장 → `CONFLICT`, `existing`/`incoming`이 각각 예전/새 명세, 저장된 값은 예전 그대로; `overwrite=true` → `REPLACED`, 저장 값이 새 명세.
  - `keepsFramesSeparate`: 같은 제목, PHONE_ANDROID·PHONE_IOS → 2개.
  - `stepWithoutSpecIsRejected`: 명세 없는 단계 → `ResponseStatusException` 상태 400.
  - `matchRetargetsOrEmpty`: `match(..., PHONE_ANDROID, "계정", "알림")` → 누를 곳 "알림"; 없는 버튼·다른 틀·다른 이름 → empty.
  - `brokenStoredSpecIsSkipped`: 리포지토리로 `specJson`을 `{"header":{}}`로 바꾼(엔티티에 테스트용 접근이 없으면 `EntityManager`의 네이티브 `UPDATE service_screen SET spec_json = ...`) 뒤 `list`는 비고 `match`는 empty.
  - `deletingServiceDeletesScreens`: 저장 후 `GuideAdminService.deleteSubscription(netflixId)` + flush → 예외 없음, 모음 0개.
- [ ] **Step 2: Run** `.\gradlew.bat test --offline --no-daemon --tests "*ServiceScreenServiceTest"` — Expected: 컴파일 실패.
- [ ] **Step 3: Implement** 엔티티·리포지토리·서비스와 `deleteSubscription`의 `serviceScreenRepository.deleteAllBySubscription_Id(id)`(단계 삭제와 같은 자리). 서비스 클래스는 `@Transactional(readOnly = true)`, 쓰기 메서드만 `@Transactional`(기존 서비스와 같은 방식).
- [ ] **Step 4: Run** the same command — Expected: PASS.
- [ ] **Step 5: Commit** 위 파일들, `git commit -m "feat: ServiceScreen collection with save, compare, match (#97)"`

### Task 3: 관리자 화면 — 저장 버튼·비교·불러오기·목록

**Files:**
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/controller/AdminGuideController.java`
- Modify: `src/main/resources/templates/admin/step-form.html`
- Modify: `src/main/resources/templates/admin/subscription-form.html` (해지 단계 섹션 다음에 "화면 모음" 섹션)
- Modify: `src/main/resources/static/js/step-spec-editor.js` (불러오기 칸), `src/main/resources/static/css/compact-pages.css`(비교 2열·모음 목록), `fragments/layout.html`(v=39), `service-worker.js`(v43), `step-form.html`의 스크립트 `?v=2`
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/web/AdminServiceScreenTest.java`

**Interfaces:**
- Consumes: `ServiceScreenService` 전부 (Task 2).
- Produces (주소):
  - `POST /admin/guides/{id}/steps/{stepId}/save-screen` (`overwrite` 기본 false) — SAVED/SAME → 단계 수정 화면으로 redirect + flash "화면 모음에 저장했어요."; REPLACED → "모음 그림을 바꿨어요."; CONFLICT → redirect 없이 단계 수정 화면을 그대로 그리고 모델에 `screenConflictExisting`, `screenConflictIncoming`(ScreenSpec)과 안내 "같은 이름의 화면이 이미 모음에 있어요. 두 그림을 비교해 보세요."
  - `POST /admin/guides/{id}/screens/{screenId}/for-step` (`targetLabel`) — `application/json`, `forStep(...).write()`.
  - `POST /admin/guides/{id}/screens/{screenId}/delete` — 서비스 수정 화면으로 redirect + "화면 모음에서 지웠어요."
  - 단계 폼 모델: `storedSpec`(수정 화면에서 `step.getScreenSpec()`, 새 단계는 없음), `screens`(`list(id)`); 서비스 폼 모델: `screens`.
- 화면 규칙:
  - 저장 버튼 폼은 단계 폼 바깥(미리보기 섹션 아래)에 둔다(폼 안에 폼 금지). `storedSpec != null`일 때만, 옆에 "단계를 먼저 저장한 그림이 들어가요".
  - 비교: 두 그림을 `fragments/screen :: screen`으로 나란히("지금 모음" / "새 그림"), 아래 "모음 그림 바꾸기" 버튼(`overwrite=true`).
  - 불러오기: 편집기 `data-spec-fields` 안 맨 위 `<select data-spec-load>`(첫 옵션 "모음에서 불러오기…", 옵션 값 = for-step 주소, 글 = "기기 틀 · 화면 이름"), `screens`가 비면 그리지 않는다. JS는 고르면 for-step에 `targetLabel`을 보내 받은 JSON을 `json` 칸에 넣고 `fill`·`preview` 후 선택을 첫 옵션으로 되돌린다.
  - 서비스 폼 "화면 모음": 비면 "아직 모음에 저장한 화면이 없어요. 단계 수정 화면에서 저장할 수 있어요." 있으면 표(기기 틀, 이름, 저장한 날, 작은 그림, 삭제 버튼).

- [ ] **Step 1: Write the failing tests** (`AdminServiceScreenTest`, `@WithMockUser(roles = "ADMIN")`)
  - `saveButtonOnlyWhenStepHasSpec`: 명세 있는 단계 수정 화면에 `save-screen`과 "단계를 먼저 저장한 그림이 들어가요"; 명세 없는 단계·새 단계 화면에는 없다.
  - `saveRedirectsWithMessage`: POST save-screen → redirect `/admin/guides/{id}/steps/{stepId}/edit`, flash `message` = "화면 모음에 저장했어요.".
  - `conflictShowsBothPictures`: 같은 제목 다른 명세 저장 → 200, "두 그림을 비교해 보세요", `screen-spec` 2번 이상, `overwrite`; 이어서 `overwrite=true` → flash "모음 그림을 바꿨어요.".
  - `forStepReturnsRetargetedJson`: 응답을 `ScreenSpec.read` → `targetLabel()` = 보낸 `targetLabel`.
  - `otherServiceScreenIs404`: 넷플릭스 화면 번호를 다른 서비스 주소로 for-step·delete → 404.
  - `serviceFormListsAndDeletes`: 서비스 수정 화면에 "화면 모음"·화면 이름·`screen-spec`; delete → 목록 0개.
  - `editorHasLoaderWhenCollectionExists`: 모음이 있을 때 단계 수정 화면에 `data-spec-load`, 없으면 없다.
  - `collectionIsAdminOnly`: `@WithMockUser(roles = "USER")`로 save-screen → 403.
- [ ] **Step 2: Run** `.\gradlew.bat test --offline --no-daemon --tests "*AdminServiceScreenTest"` — Expected: FAIL.
- [ ] **Step 3: Implement** 컨트롤러·템플릿·JS·CSS·버전 숫자.
- [ ] **Step 4: Run** `.\gradlew.bat test --offline --no-daemon` — Expected: 전체 PASS(기존 `AdminGuideFormTest.newStepPreviewHasNoNull` 포함).
- [ ] **Step 5: Commit** 위 파일들, `git commit -m "feat: admin screen collection save, compare, load and list (#97)"`

### Task 4: [그림 만들기]에서 모음 쓰기

**Files:**
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/service/SubmissionService.java` (`withScreens`)
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/web/AdminPictureGenerationTest.java`

**Interfaces:**
- Consumes: `ServiceScreenService.match(Long, ScreenSpec.Frame, String, String)` (Task 2), `findSameNameSubscription(Submission)`.

- [ ] **Step 1: Write the failing tests** (넷플릭스 모음에 PHONE_ANDROID "계정" 화면 — 부품 "알림"(r1c1), "멤버십 해지"(r2c1, target) — 을 `ServiceScreenRepository`로 직접 저장, 제보 이름 "넷플릭스")
  - `collectionSpecIsUsedWhenNameAndTargetMatch`: AI 단계 `("계정", "알림", "middle")`, 캡처 없음, 기기 ANDROID → 저장된 명세 = 모음 명세의 `retarget("알림")`.
  - `ownCaptureSpecBeatsCollection`: 그 단계만 쓰는 캡처 + 누를 곳 같은 AI 명세 → AI 명세(틀만 제보 기기).
  - `collectionNeedsSameFrame`: 기기 IOS → `fromStep(..., PHONE_IOS)`.
  - `collectionNeedsTargetInScreen`: 누를 버튼 "구독 취소" → `fromStep`.
  - `collectionIsNotSentToAi`: `verify(parser).parse(anyString(), argThat(text -> !text.contains("알림")), anyList())` — 제보 글에 "알림"이 없을 때 AI 글에도 없다.
- [ ] **Step 2: Run** `.\gradlew.bat test --offline --no-daemon --tests "*AdminPictureGenerationTest"` — Expected: 새 테스트 FAIL.
- [ ] **Step 3: Implement** `withScreens`에서 `findSameNameSubscription`으로 서비스 번호를 한 번 찾고, 3b 조건이 안 맞는 단계마다 `match(id, frame(device), step.screen(), step.target())` → 있으면 그것, 없으면 `fromStep`.
- [ ] **Step 4: Run** `.\gradlew.bat test --offline --no-daemon` — Expected: 전체 PASS.
- [ ] **Step 5: Commit** 두 파일, `git commit -m "feat: picture generation reuses the service screen collection (#97)"`

### Task 5: 화면 확인·인계 문서·PR

**Files:**
- Modify: `docs/superpowers/handoff-2026-11-25.md` ("최근 완료"에 #97, "다음 할 일" 1번을 5단계 캡처 표시로, 테스트 개수, `CACHE_NAME` 숫자)
- Modify: `docs/superpowers/specs/2026-12-08-guide-picture-design.md` 7장 4단계 행에 "완료 #97"

- [ ] **Step 1:** 로컬 서버(`$env:SERVER_PORT='8084'; .\gradlew.bat bootRun --offline --args='--spring.profiles.active=local-test'`) + Playwright(Chrome)로: 단계에 명세 저장 → 모음 저장 → 다른 단계에서 불러오기(누를 곳 옮김) → 같은 이름 다른 그림 저장 시 비교 → 바꾸기 → 서비스 수정 화면 목록·삭제. 1440px·375px 캡처, 가로 넘침 없음, 콘솔 오류 0.
- [ ] **Step 2:** 인계 문서·상위 설계 갱신.
- [ ] **Step 3: Commit, push, PR**(`Closes #97`), 머지(merge commit), Railway 배포 확인(`railway deployment list --service app`, 시작 로그, 주요 화면 200).
