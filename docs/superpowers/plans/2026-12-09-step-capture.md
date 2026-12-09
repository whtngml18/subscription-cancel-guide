# 안내 단계에 실제 캡처 보여 주기 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 검토 중 관리자가 단계마다 "이 캡처로 보여 주기"(누를 곳 + 개인정보 확인)를 정하면, 승인할 때 가린 캡처 + 누를 곳 테두리 이미지를 만들어 서비스 해지 안내·결제처 안내 단계에 붙이고 공개 안내에 보여 준다.

**Architecture:** AI 단계 JSON의 새 칸 `AiStep.capture`(`StepCapture`: 검토 중 `plan` / 공개 `id`)가 계획과 이미지 번호를 나른다. `StepCaptureService`가 계획 저장·미리보기·승인 때 이미지 만들기(`materialize`)를 맡고, 이미지는 새 표 `guide_capture`(`GuideCapture`)에 둔다. 서비스 단계는 `GuideStep.captureId`, 결제처 안내는 `illustration_json` 안의 `capture.id`로 가리킨다. 공개 `/captures/{id}`가 이미지를 보낸다.

**Tech Stack:** Spring Boot 4.1, JPA(H2 테스트 / MySQL 운영), Thymeleaf, Jackson 3(`tools.jackson`), Java2D, 바닐라 JS, JUnit 5 + MockMvc.

**Spec:** `docs/superpowers/specs/2026-12-09-step-capture-design.md`

## Global Constraints

- 안내용 이미지는 **승인할 때만** 만든다. 검토 중에는 계획만 저장한다.
- 계획 저장 조건: 캡처가 `DONE`이고 네모 목록이 정상, 제보가 검토 중, 누를 곳이 그림 안·8px 이상, "개인정보를 모두 가렸어요" 체크.
- 승인 때 계획의 `version`이 `SubmissionScreenshot.version`과 다르거나 캡처가 `DONE`·정상이 아니면 그 단계 캡처는 빼고 센다.
- 누를 곳 테두리: 색 `#E8590C`, 두께 6px, 네모 바깥쪽, 그림 안에 글씨 없음.
- 공개 `/captures/{id:[0-9]+}`: `image/jpeg`, `Cache-Control: public, max-age=31536000, immutable`. 없으면 404.
- 관리자 폼(`createStep`·`updateStep`)은 요청의 `captureId`를 쓰지 않는다. `captureId`는 승인(`replaceSteps`)에서만 들어가고 [캡처 빼기]에서만 빠진다.
- AI 답(`[그림 만들기]`)에 `capture`가 있어도 버린다.
- `AiStep.capture`가 null이면 JSON에 `capture` 키를 쓰지 않는다(기존 JSON 그대로).
- 한국어 문구(그대로):
  - 저장: "이 단계는 실제 캡처로 보여 줘요. 승인할 때 안내용 이미지가 만들어져요."
  - 체크 없음: "개인정보를 모두 가렸는지 확인해 주세요."
  - 누를 곳 없음·밖·작음: "누를 곳을 그림 위에 끌어서 그려 주세요."
  - 계획 빼기: "이 단계는 그림으로 보여 줘요."
  - 승인 때 뺌(뒤에 붙임): " 캡처 N개는 가린 곳이 바뀌어 다시 확인이 필요해서 빼고 승인했어요."
  - 단계 수정 [캡처 빼기]: "캡처를 빼고 그림으로 보여 줘요."
  - 안내 표시: "실제 화면 캡처 · 개인정보는 가렸어요"
  - alt: "실제 화면 캡처. {화면 이름} 화면에서 {버튼}을(를) 누르세요"
  - [그림 만들기] 옆 안내: "다시 만들면 '캡처로 보여 주기'로 정한 것도 사라져요."
- 커밋할 때 `git add`에 파일을 하나씩 적는다. 역슬래시가 든 파일은 Write/Edit 도구로 쓴다(Bash heredoc 금지). CSS·JS를 바꾸면 `service-worker.js` `CACHE_NAME`(지금 v44)을 올린다.
- 테스트: `.\gradlew.bat test --offline --no-daemon`. 커밋 메시지 끝에 `(#102)`.

## Review Focus

1. 계획 저장 뒤 관리자가 5a 고치기 화면에서 네모를 더함 → 승인 때 그 단계 캡처는 빠지고 알림. (Task 4 `skipsWhenMasksChangedAfterPlan`)
2. 같은 캡처를 두 단계가 씀 → 이미지 두 개, 한 단계 [캡처 빼기]가 다른 단계 이미지를 지우지 않음. (Task 5 `removingOneStepKeepsOther`)
3. 관리자 단계 폼 POST에 `captureId`를 넣어 보냄 → 무시. (Task 5 `formCaptureIdIsIgnored`)
4. [그림 만들기]로 단계가 줄어든 뒤 예전 단계 번호로 캡처 화면 접근 → 404. (Task 3 `unknownStepIs404`)
5. 단계 가져오기를 체크하지 않고 승인 → 이미지를 만들지 않음. (Task 4 `noImportCreatesNoCapture`)

---

### Task 1: `StepCapture`와 AI 단계 JSON

**Files:**
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/dto/StepCapture.java`
- Modify: `dto/AiStep.java`, `ai/AiStepsJson.java`, `dto/GuideStepForm.java`, `service/SubmissionService.java`(`generatePicture`)
- Test: `src/test/java/.../ai/AiStepsJsonTest.java`, `web/AdminPictureGenerationTest.java`

**Interfaces:**
- Produces:
  - `record StepCapture(Plan plan, Long id)` + `record Plan(int order, int x, int y, int width, int height, long version)`; `static StepCapture ofPlan(Plan)`, `static StepCapture ofId(long)`; `@JsonInclude(NON_NULL)`. `StepCapture.Lenient`(ValueDeserializer): 형식이 틀리거나 `plan`·`id`가 둘 다 없거나 둘 다 있거나 값이 음수·0(너비·높이·order·id)이면 null.
  - `AiStep`에 9번째 칸 `@JsonInclude(NON_NULL) @JsonDeserialize(using = StepCapture.Lenient.class) StepCapture capture`. 기존 7·8칸 생성자는 `capture = null`로 남긴다. `AiStep withCapture(StepCapture)`. `withImage`·`withSpec`은 `capture`를 유지.
  - `AiStepsJson.read`는 `step.capture()`를 그대로 옮긴다.
  - `GuideStepForm.captureId`(Long) + getter/setter. `AiStep.toForm()`은 `capture != null && capture.id() != null`이면 `captureId`를 채운다.
  - `SubmissionService.generatePicture`: AI 결과 단계마다 `withCapture(null)`.

- [ ] **Step 1: 실패하는 테스트**
  - `AiStepsJsonTest.keepsCapturePlanAndId`: 단계 1에 `{"plan":{"order":2,"x":10,"y":20,"width":30,"height":40,"version":3}}`, 단계 2에 `{"id":17}` → `read(json, 5)` 결과 `capture().plan().order() == 2`, `capture().id() == 17`; `write` 결과를 다시 읽어도 같다.
  - `AiStepsJsonTest.brokenCaptureIsNull`: `{"plan":{"order":0,...}}`, `{"id":"x"}`, `{"plan":{...},"id":3}`, `{}` → 각각 그 단계 `capture() == null`, 단계는 남음.
  - `AiStepsJsonTest.nullCaptureNotWritten`: capture 없는 단계를 `write` → 결과에 `"capture"` 글자 없음.
  - `AiStepsJsonTest.toFormCarriesCaptureId`: `ofId(17)` 단계의 `toForm().getCaptureId() == 17`, `ofPlan(..)`은 null.
  - `AdminPictureGenerationTest.aiCaptureIsDropped`: 파서가 `capture = ofId(5)`인 단계를 돌려줌 → 저장된 단계 `capture() == null`.
- [ ] **Step 2: 실행** `--tests "*AiStepsJsonTest" --tests "*AdminPictureGenerationTest"` — Expected: 컴파일 실패.
- [ ] **Step 3: 구현** 위 Interfaces.
- [ ] **Step 4: 실행** 같은 명령 + 전체 — Expected: PASS.
- [ ] **Step 5: 커밋** `feat: step capture field in AI steps json (#102)`

### Task 2: 이미지 저장·그리기·공개 표시

**Files:**
- Create: `domain/GuideCapture.java`, `repository/GuideCaptureRepository.java`, `controller/CaptureController.java`
- Modify: `domain/GuideStep.java`(`captureId` 칸 `capture_id`, `void attachCapture(Long)`, `void detachCapture()`), `mask/MaskRenderer.java`, `templates/fragments/steps.html`, `static/css/site.css`, `static/service-worker.js`(v45)
- Test: `mask/MaskRendererTest.java`, `web/CaptureDisplayTest.java`

**Interfaces:**
- Produces:
  - `GuideCapture(byte[] data)` — `id`, `data`(`@Lob`, `length = 5_242_880`), `createdAt`(`LocalDateTime`). `CONTENT_TYPE = "image/jpeg"`.
  - `GuideCaptureRepository extends JpaRepository<GuideCapture, Long>`.
  - `MaskRenderer.renderWithTarget(byte[] jpeg, List<MaskBox> boxes, MaskBox target) -> byte[]` — 회색 네모를 칠한 뒤 `target` 바깥쪽으로 6px 테두리(`#E8590C`, 그림 밖은 잘림). `public static final Color TARGET = new Color(0xE8, 0x59, 0x0C)`.
  - `GET /captures/{id:[0-9]+}` — Global Constraints의 헤더.
  - `fragments/steps :: picture`: `step.captureId != null`이면 `<figure class="step-capture">` 안에 `<img src="/captures/{id}" alt=...>`와 `<figcaption>실제 화면 캡처 · 개인정보는 가렸어요</figcaption>`, 아니면 지금 그대로. (`GuideStep`과 `GuideStepForm` 둘 다 `getCaptureId()`가 있어야 한다.)

- [ ] **Step 1: 실패하는 테스트**
  - `MaskRendererTest.renderWithTargetDrawsBorderOutside`: 200×200 흰 JPEG, 가릴 네모 (16,16,32,32), target (96,96,48,48) → (32,32) 회색, target 바로 바깥 (93,120) `TARGET`에 가까움(채널 ±24), target 안쪽 (120,120) 흰색에 가까움.
  - `CaptureDisplayTest.servesCaptureWithCacheHeaders`: 저장한 `GuideCapture` → `/captures/{id}` 200, `image/jpeg`, `Cache-Control`이 `public, max-age=31536000, immutable`, 바이트 같음. 없는 번호 404. 로그인 없이 접근.
  - `CaptureDisplayTest.guidePageShowsCaptureStep`: 서비스 단계 2개 중 1개에 `attachCapture(id)` → `/guide/{slug}`에 `/captures/{id}`, "실제 화면 캡처 · 개인정보는 가렸어요", alt "실제 화면 캡처. 계정 화면에서 멤버십 해지을(를) 누르세요"; 다른 단계는 예전 그림(`mini-phone` 또는 `screen-spec`).
- [ ] **Step 2: 실행** `--tests "*MaskRendererTest" --tests "*CaptureDisplayTest"` — Expected: 실패.
- [ ] **Step 3: 구현** 위 Interfaces. 그림 크기는 `max-width: 100%`, 375px에서 넘치지 않게.
- [ ] **Step 4: 실행** 같은 명령 + 전체 — Expected: PASS.
- [ ] **Step 5: 커밋** `feat: guide capture storage, target border and public display (#102)`

### Task 3: 검토 중 "캡처로 보여 주기"

**Files:**
- Create: `service/StepCaptureService.java`, `service/StepCaptureException.java`, `controller/AdminStepCaptureController.java`, `templates/admin/step-capture.html`, `static/js/step-capture-editor.js`
- Modify: `templates/admin/submission.html`(단계마다 버튼·표시, [그림 만들기] 옆 안내), `static/css/site.css`
- Test: `web/AdminStepCaptureTest.java`

**Interfaces:**
- Consumes: `StepCapture`(Task 1), `renderWithTarget`(Task 2), 5a의 `SubmissionScreenshotRepository.findBySubmissionIdAndImageOrder`, `MaskBoxesJson`, `MaskRenderer`, `SubmissionScreenshot.getVersion()`, `effectiveMaskStatus()`.
- Produces:
  - `StepCaptureService.form(Long submissionId, int index) -> StepCaptureForm` — `record StepCaptureForm(int index, AiStep step, int order, int width, int height, StepCapture.Plan plan)`. 단계 없음·`image` 없음·캡처 없음 404, 캡처가 `DONE`·정상 아님 또는 제보 검토 끝 409.
  - `void savePlan(Long submissionId, int index, int x, int y, int width, int height, boolean confirmed)` — 실패는 `StepCaptureException(message)`(문구는 Global Constraints). 성공하면 그 단계 `withCapture(ofPlan(new Plan(order, x, y, width, height, screenshot.getVersion())))`를 제보 JSON에 저장.
  - `void removePlan(Long submissionId, int index)`.
  - `byte[] preview(Long submissionId, int index)` — 계획 없으면 404. 지금 네모 목록 + 계획의 누를 곳으로 `renderWithTarget`.
  - 주소(`/admin/submissions/{id}/steps/{index}/capture`): `GET` 화면, `POST` 저장(`x`,`y`,`width`,`height`,`confirmed`), `GET /preview`(`no-store`), `POST /remove`. POST 뒤 검토 화면(`/admin/submissions/{id}`)으로 redirect + flash.
  - 화면: 가린 캡처(`/admin/submissions/{id}/screenshots/{order}`) 위 끌기(5a `screenshot-mask-editor.js`처럼 화면 좌표 → 픽셀, 손을 떼면 폼만 채우고 보내지 않음, 그린 네모는 남김), 체크박스 "개인정보를 모두 가렸어요", [저장]. 계획이 있으면 미리보기 이미지와 [그림으로 보여 주기](remove).
  - 검토 화면: 캡처가 `DONE`인 단계마다 [이 캡처로 보여 주기] 링크, 계획이 있으면 "실제 캡처로 보여 줘요" 표시.

- [ ] **Step 1: 실패하는 테스트** (`@SpringBootTest @AutoConfigureMockMvc @Transactional @WithMockUser(roles = "ADMIN")`, 5a `AdminScreenshotMaskTest`처럼 캡처 `markMasked`)
  - `savesPlanWithVersion`: 저장 → flash "이 단계는 실제 캡처로 보여 줘요. 승인할 때 안내용 이미지가 만들어져요.", 제보 JSON 단계의 `capture().plan()`이 좌표·order·현재 version.
  - `rejectsUnconfirmedOrBadBox`: 체크 없음 → "개인정보를 모두 가렸는지 확인해 주세요.", 7px·그림 밖 → "누를 곳을 그림 위에 끌어서 그려 주세요.", 계획 없음.
  - `pendingCaptureIs409`: 캡처 PENDING → GET·POST 409.
  - `unknownStepIs404`: 단계 2개인 제보에 `/steps/5/capture` → 404.
  - `previewDrawsTarget`: 저장 뒤 `/preview` 200 `image/jpeg` `no-store`; 계획 없으면 404.
  - `removePlan`: remove → flash "이 단계는 그림으로 보여 줘요.", `capture() == null`.
  - `reviewPageShowsButton`: 검토 화면에 `/steps/0/capture` 링크와 "다시 만들면 '캡처로 보여 주기'로 정한 것도 사라져요."
- [ ] **Step 2: 실행** `--tests "*AdminStepCaptureTest"` — Expected: 실패.
- [ ] **Step 3: 구현** 위 Interfaces.
- [ ] **Step 4: 실행** 같은 명령 + 전체 — Expected: PASS.
- [ ] **Step 5: 커밋** `feat: admin chooses a capture and target for a step before approval (#102)`

### Task 4: 승인 때 이미지 만들기

**Files:**
- Modify: `service/StepCaptureService.java`, `service/SubmissionService.java`(`approveAsNew`·`approveToExisting`·`importAiSteps`), `service/PaymentGuideService.java`(`publishReport`), `service/GuideAdminService.java`(`replaceSteps`), `controller/AdminSubmissionController.java`(문구), 호출하는 테스트들
- Create: `dto/ApprovalResult.java`
- Test: `web/StepCaptureApprovalTest.java`

**Interfaces:**
- Consumes: Task 1~3.
- Produces:
  - `record Materialized(List<AiStep> steps, int skipped)`; `StepCaptureService.materialize(Long submissionId, List<AiStep> steps) -> Materialized` — 계획 있는 단계: 검사 통과 시 `renderWithTarget` → `GuideCapture` 저장 → `withCapture(ofId(id))`, 아니면 `withCapture(null)` + `skipped++`. 계획 없는 단계는 `withCapture(null)`.
  - `record ApprovalResult(Long subscriptionId, int skippedCaptures)`; `approveAsNew(...)`·`approveToExisting(...)`이 이것을 돌려준다(원본 캡처 삭제 전에 `materialize`).
  - `PaymentGuideService.publishReport(Submission report, List<AiStep> steps)` — `steps`가 비었거나 null이면 그림 없음. 지금처럼 `image`·`note`를 빼고(`read`/`write` 한 번 거침) `capture`는 `id`만 남는다. (이전 그림의 캡처 정리는 Task 5가 맡는다.)
  - `GuideAdminService.replaceSteps`: 폼의 `captureId`를 새 단계에 `attachCapture`.
  - 승인 문구: `approvalMessage(...)` 뒤에 `skippedCaptures > 0`이면 Global Constraints의 뺌 문구.

- [ ] **Step 1: 실패하는 테스트** (`StepCaptureApprovalTest`, 캡처 DONE + 계획 저장까지 준비하는 도우미)
  - `approveAttachesCaptureToGuideStep`: 새 서비스로 승인(단계 가져오기) → 그 단계 `captureId` 있음, `/captures/{id}` 200이고 원본 바이트와 다름, 원본 캡처 삭제됨.
  - `approveToPaymentGuideKeepsOnlyId`: 제보 환경이 있는 제보 승인 → `illustration_json`에 `"capture":{"id":` 있고 `"plan"` 없음.
  - `skipsWhenMasksChangedAfterPlan`: 계획 저장 뒤 `ScreenshotMasker.addManual` → 승인 → `captureId == null`, `guide_capture` 0개, flash에 " 캡처 1개는 가린 곳이 바뀌어 다시 확인이 필요해서 빼고 승인했어요."
  - `noImportCreatesNoCapture`: `importAiSteps=false` 승인 → `guide_capture` 0개.
  - 기존 `approveAsNew`/`approveToExisting`/`publishReport` 호출 테스트는 새 반환값·인자에 맞춘다.
- [ ] **Step 2: 실행** `--tests "*StepCaptureApprovalTest"` — Expected: 실패.
- [ ] **Step 3: 구현** 위 Interfaces.
- [ ] **Step 4: 실행** 전체 — Expected: PASS.
- [ ] **Step 5: 커밋** `feat: create guide captures on approval (#102)`

### Task 5: 캡처 빼기와 정리

**Files:**
- Modify: `service/StepCaptureService.java`(`deleteCaptures`), `service/GuideAdminService.java`(`replaceSteps`·`deleteStep`·`deleteSubscription`·`createStep`·`updateStep`·새 `removeCapture`), `service/PaymentGuideService.java`(`publishReport`·`save`), `controller/AdminGuideController.java`, `templates/admin/step-form.html`
- Test: `web/StepCaptureCleanupTest.java`

**Interfaces:**
- Produces:
  - `StepCaptureService.deleteCaptures(Collection<Long> ids)`, `Set<Long> captureIds(String illustrationJson)`(깨진 JSON이면 빈 집합).
  - `GuideAdminService.removeCapture(Long subscriptionId, Long stepId)` + `POST /admin/guides/{id}/steps/{stepId}/remove-capture` → 단계 수정 화면으로 redirect, flash "캡처를 빼고 그림으로 보여 줘요."
  - 단계 수정 화면: `captureId`가 있으면 "실제 화면 캡처" 미리보기(`/captures/{id}`)와 [캡처 빼고 그림으로 보여 주기] 폼.
  - 정리 규칙은 설계 6장 그대로. `createStep`(관리자 폼)·`updateStep`은 폼의 `captureId`를 쓰지 않는다.

- [ ] **Step 1: 실패하는 테스트**
  - `replaceStepsDeletesUnusedCaptures`: 캡처 붙은 단계가 있는 서비스에 새 단계로 `replaceSteps`(캡처 없음) → 예전 `guide_capture` 지워짐.
  - `deleteStepAndSubscriptionDeleteCaptures`: 단계 삭제 → 그 캡처 지워짐; 서비스 삭제 → 단계 캡처와 결제처 안내 캡처 모두 지워짐.
  - `removingOneStepKeepsOther`: 두 단계에 서로 다른 캡처 → 한 단계 remove-capture → 그 단계 `captureId == null`, 그 이미지 404, 다른 이미지 200.
  - `formCaptureIdIsIgnored`: 단계 새로 만들기·수정 POST에 `captureId=999` → 저장된 단계 `captureId`는 그대로(null 또는 원래 값).
  - `publishReportReplacesOldCaptures`: 결제처 안내를 캡처 있는 제보로 한 번, 다른 캡처로 한 번 더 승인 → 첫 이미지 지워짐.
  - `paymentGuideSaveDeletesRemovedGuideCaptures`: 결제처 안내 관리 저장에서 그 줄을 빼면 그 안내의 캡처 지워짐, 남는 안내의 캡처는 그대로.
  - `stepFormShowsRemoveButton`: 캡처 단계 수정 화면에 `/captures/{id}`와 `/remove-capture`.
- [ ] **Step 2: 실행** `--tests "*StepCaptureCleanupTest"` — Expected: 실패.
- [ ] **Step 3: 구현** 위 Interfaces.
- [ ] **Step 4: 실행** 전체 — Expected: PASS.
- [ ] **Step 5: 커밋** `feat: remove step captures and delete unused ones (#102)`

### Task 6: 화면 확인·인계·PR

- [ ] **Step 1: 화면 확인** 5a처럼 임시 테스트로 HTML·이미지를 `output/`에 저장하고 Playwright + Chrome: 캡처로 보여 주기 화면에서 끌어 그리기(폼 값이 원본 픽셀), 미리보기, 공개 안내 화면 1440px·375px 가로 넘침 없음. 임시 테스트는 지운다.
- [ ] **Step 2: 전체 테스트** — Expected: PASS(개수 기록).
- [ ] **Step 3: 인계 문서·상위 설계 7장** 고치기, 커밋 `docs: handoff and picture design after step capture (#102)`.
- [ ] **Step 4: 브랜치 전체 검토**(새 리뷰어) → 중요한 지적 수정.
- [ ] **Step 5: 사용자 허락 뒤** push → PR(`Closes #102`) → 머지 → 배포 확인(시작 로그, 공개 안내 화면이 그대로 열림, 없는 `/captures/{id}` 404, 가상 캡처 제보로 "캡처로 보여 주기" 저장·미리보기까지 확인한 뒤 **반려**. 가짜 안내가 공개되지 않도록 운영에서는 승인하지 않는다. 승인 흐름은 테스트와 로컬 화면 확인으로 검증한다).
