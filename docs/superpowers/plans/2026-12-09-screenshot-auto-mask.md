# 제보 캡처 개인정보 자동 가리기 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 제보 캡처의 개인정보를 서버가 OCR(tesseract)과 Gemini로 자동으로 찾아 회색 네모로 가리고, 관리자는 가린 그림만 보며 네모를 더하거나 서버 확인을 거쳐서만 뺄 수 있게 한다.

**Architecture:** 새 패키지 `mask`가 네모 모델·합치기·그림 그리기·OCR·처리 서비스를 맡는다. Gemini 호출은 기존 `ai` 패키지 방식을 따른 `PrivacyBoxClient`가 맡는다. `SubmissionScreenshot`에 상태·시도 횟수·네모 JSON 칸을 더하고, 1분마다 도는 `ScreenshotMaskJob`이 `ScreenshotMasker.processOne`을 부른다. 관리자 캡처 주소는 가린 그림만 보내고, 새 `AdminScreenshotMaskController`가 고치기 화면을 맡는다.

**Tech Stack:** Spring Boot 4.1, Spring Data JPA(Hibernate 6, H2 테스트 / MySQL 운영), Thymeleaf, Jackson 3(`tools.jackson`), Java2D(`ImageIO`), tesseract CLI, 바닐라 JS, JUnit 5 + MockMvc + `MockRestServiceServer`.

**Spec:** `docs/superpowers/specs/2026-12-09-screenshot-auto-mask-design.md`

## Global Constraints

- 원본 JPEG를 그대로 응답하는 코드 경로가 없어야 한다. 관리자 캡처 주소는 `DONE` → 네모 칠한 그림, `PENDING` → 404, `FAILED`·네모 JSON 깨짐 → 전체 회색.
- 회색은 `#9AA0A6`. 그림 안에 글씨를 쓰지 않는다. 응답은 `Cache-Control: no-store`.
- 네모 좌표는 저장된 JPEG 픽셀 기준. 자동 네모는 사방 6px 넓힘, 확인 요청 잘라내기는 사방 12px, 최소 8px, 한 장 최대 50개.
- 합치기: 겹친 넓이 ≥ 작은 네모 넓이의 절반이면 감싸는 네모 하나(종류는 AI 쪽, 출처는 하나라도 AI면 `AI`).
- 자동 가리기 3번 실패 → `FAILED`. 성공 여부는 Gemini가 정한다(OCR은 없거나 실패해도 빈 결과).
- `ADMIN` 네모는 뺄 수 없고, 다시 찾기·처리 뒤에도 남는다.
- 확인 요청은 OCR(잘라낸 부분에 `PersonalInfo.find` 결과 없음)과 Gemini(`personal == false`)를 **둘 다** 통과할 때만 네모를 뺀다. tesseract가 없으면 거절. Gemini 오류·형식 오류는 "개인정보 있음".
- 로그에 OCR 글자, Gemini 답 내용, 좌표를 남기지 않는다(상태·개수·HTTP 코드만).
- 뒤에서 처리: `fixedDelay` 60초, 한 번에 최대 3장, 검토 중(`SubmissionStatus.PENDING`) 제보만. 테스트에서는 `SCREENSHOT_MASK_JOB_ENABLED=false`로 끈다.
- enum 칸은 `@JdbcTypeCode(SqlTypes.VARCHAR)` + `length = 20`(인계 문서 주의점).
- 한국어 문구(그대로 쓴다):
  - 상태: "가림 끝 · 네모 N개", "개인정보 가리는 중", "자동 가리기 실패"
  - 확인 요청: "개인정보가 아니라서 네모를 뺐어요.", "개인정보로 보여서 가린 채로 둘게요.", "지금은 글자 확인 프로그램을 쓸 수 없어서 가린 채로 둘게요."
  - 더하기: "네모를 더했어요.", 오류 "네모가 그림 밖으로 나갔어요.", "네모가 너무 작아요. 8px 이상으로 그려 주세요.", "네모는 한 장에 50개까지 그릴 수 있어요."
  - 다시 찾기·다시 시도: "자동으로 다시 찾을게요. 1~2분 뒤 새로고침해 주세요."
  - 다시 찾기 확인 안내: "OCR·AI가 찾은 네모를 지우고 다시 찾아요. 직접 그린 네모는 남아요."
  - [그림 만들기]에서 뺀 캡처: "가리기가 끝나지 않은 캡처 N장은 빼고 만들었어요."
- 커밋할 때 `git add`에 파일을 하나씩 적는다. CSS·JS를 바꾸면 `fragments/layout.html`의 `compact-pages.css(v=39)`를 40으로, `service-worker.js`의 `CACHE_NAME`(지금 `cancel-guide-v43`)을 v44로 올린다.
- 테스트: `.\gradlew.bat test --offline --no-daemon`. 커밋 메시지 끝에 `(#99)`.

## Review Focus

1. 저장된 `masks_json`이 깨져서 읽히지 않음 — 원본이 보이면 안 된다. 전체 회색으로 보내고 고치기 화면은 [자동으로 다시 찾기]만 보인다. (Task 5 `brokenMasksJsonRendersFullGray`)
2. Gemini가 범위 밖(0~1000 밖)이나 뒤집힌 좌표를 보냄 — 그 답 전체를 거절하고 다시 요청한다. 일부만 버리면 개인정보가 빠질 수 있다. (Task 4 `rejectsReversedOrOutOfRangeBox`)
3. 다른 탭에서 이미 네모를 빼서 번호가 없음 — 확인 요청이 500이 아니라 404. (Task 7 `verifyUnknownIndexIs404`)
4. 작업이 캡처를 꺼낸 뒤 제보가 승인·반려됨 — Gemini를 부르지 않고 건너뛴다. (Task 5 `skipsWhenSubmissionNoLongerPending`)
5. 관리자 네모와 자동 네모가 겹친 상태에서 다시 찾기 — 관리자 네모는 합쳐지지 않고 그대로 남는다. (Task 5 `adminBoxesSurviveRedetectAndProcessing`)

---

### Task 1: 네모 모델과 `PersonalInfo.find`

**Files:**
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/domain/MaskKind.java`, `MaskSource.java`, `MaskStatus.java`
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/mask/MaskBox.java`
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/ai/PersonalInfo.java`
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/ai/PersonalInfoTest.java`, `src/test/java/com/whtngml/subscription_cancel_guide/mask/MaskBoxTest.java`

**Interfaces:**
- Produces:
  - `enum MaskKind { EMAIL, PHONE, CARD, NAME, ADDRESS, BIRTH, PHOTO, OTHER, MANUAL }` + `String label()`: 이메일, 전화번호, 카드·계좌 번호, 이름, 주소, 생년월일, 사진, 개인정보, 직접. `static MaskKind fromAi(String)`: 이름이 맞으면 그 값, 아니면 `OTHER`(`MANUAL`은 `OTHER`로).
  - `enum MaskSource { OCR, AI, ADMIN }` + `String label()`: OCR, AI, 관리자.
  - `enum MaskStatus { PENDING, DONE, FAILED }`
  - `record MaskBox(int x, int y, int width, int height, MaskKind kind, MaskSource source, boolean checked)` + `int right()`, `int bottom()`, `long area()`, `long intersectionArea(MaskBox other)`, `MaskBox withChecked()`, `MaskBox union(MaskBox other, MaskKind kind, MaskSource source)`.
  - `PersonalInfo.find(String text) -> List<PersonalInfo.Match>`, `record Match(int start, int end, MaskKind kind)`. 기존 세 패턴 순서대로 EMAIL·PHONE·CARD, 시작 위치 순 정렬. `contains`는 그대로 둔다.

- [ ] **Step 1: 실패하는 테스트 쓰기**
  - `PersonalInfoTest.findReturnsRangesAndKinds`: `"문의 a.b@test.com 010-1234-5678"` → 두 개, 첫째 `kind == EMAIL`이고 `text.substring(start,end)`가 `"a.b@test.com"`, 둘째 `PHONE`, `"010-1234-5678"`.
  - `PersonalInfoTest.findCardNumber`: `"카드 1234 5678 9012 3456"` → 하나, `CARD`.
  - `PersonalInfoTest.findIgnoresMenus`: `"고객센터 1588-0000"`, `"1:1 문의"`, `null` → 빈 목록.
  - `MaskBoxTest.intersectionAndUnion`: (0,0,10,10)과 (5,5,10,10) → `intersectionArea == 25`, `union`은 (0,0,15,15). 안 겹치면 0.
  - `MaskBoxTest.fromAiFallsBackToOther`: `fromAi("NAME") == NAME`, `fromAi("nickname") == OTHER`, `fromAi("MANUAL") == OTHER`, `fromAi(null) == OTHER`.
- [ ] **Step 2: 실행** `.\gradlew.bat test --offline --no-daemon --tests "*PersonalInfoTest" --tests "*MaskBoxTest"` — Expected: 컴파일 실패.
- [ ] **Step 3: 구현** 위 Interfaces 그대로.
- [ ] **Step 4: 실행** 같은 명령 — Expected: PASS.
- [ ] **Step 5: 커밋** `git commit -m "feat: mask box model and PersonalInfo.find (#99)"`

### Task 2: 합치기·JSON·그림 그리기

**Files:**
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/mask/MaskBoxes.java`, `MaskBoxesJson.java`, `MaskRenderer.java`
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/mask/MaskBoxesTest.java`, `MaskBoxesJsonTest.java`, `MaskRendererTest.java`

**Interfaces:**
- Consumes: `MaskBox`, `MaskKind`, `MaskSource` (Task 1).
- Produces:
  - `final class MaskBoxes`: 상수 `PAD = 6`, `MIN_SIZE = 8`, `MAX_BOXES = 50`. `static List<MaskBox> combine(List<MaskBox> ocr, List<MaskBox> ai, int width, int height)` — 넓히기 → 자르기 → `MIN_SIZE` 미만 버리기 → 합치기(바뀌지 않을 때까지 반복). `static MaskBox pad(MaskBox box, int pad, int width, int height)`.
  - `@Component MaskBoxesJson(JsonMapper)`: `String write(List<MaskBox>)`, `List<MaskBox> read(String json)` — null·빈 글은 빈 목록, 형식이 틀리면 `IllegalStateException`.
  - `@Component MaskRenderer`: `byte[] render(byte[] jpeg, List<MaskBox> boxes)`, `byte[] fullGray(byte[] jpeg)`, `byte[] crop(byte[] jpeg, MaskBox box)`(사방 12px, 그림 안으로 자름), `java.awt.Dimension size(byte[] jpeg)`. 모두 JPEG 출력. 읽을 수 없는 JPEG면 `IllegalStateException`.

- [ ] **Step 1: 실패하는 테스트 쓰기**
  - `MaskBoxesTest.padsAndClips`: 100×100 그림, OCR (2,2,10,10) → (0,0,18,18).
  - `MaskBoxesTest.dropsTooSmall`: 넓힌 뒤에도 8px 미만이 되는 경우는 그림 끝에서 잘린 네모뿐 — (99,50,1,1)을 100×100에서 → 빈 목록.
  - `MaskBoxesTest.mergesHalfOverlap`: OCR (10,10,40,20) EMAIL + AI (12,12,40,20) NAME → 하나, `kind == NAME`, `source == AI`, 두 네모(넓힌 뒤)를 감쌈.
  - `MaskBoxesTest.keepsSmallOverlapSeparate`: 겹친 넓이가 작은 네모의 절반 미만 → 두 개.
  - `MaskBoxesJsonTest.roundTrip`: `checked` 포함 두 개 → `read(write(x))`가 같음. `read(null)`·`read("")` 빈 목록. `read("{oops")` → `IllegalStateException`.
  - `MaskRendererTest.rendersGrayInsideOnly`: 100×80 빨간 JPEG, 네모 (10,10,20,20) → 결과 (20,20) 픽셀이 `#9AA0A6`에 가깝고(채널 차이 ≤ 12, JPEG 손실), (60,60)은 빨강에 가까움.
  - `MaskRendererTest.fullGrayKeepsSize`: 크기 같고 (5,5)·(95,75)가 회색.
  - `MaskRendererTest.cropAddsTwelvePixels`: 100×80에서 (40,30,10,10) → 결과 크기 34×34. (0,0,10,10) → 22×22(그림 안으로 자름).
- [ ] **Step 2: 실행** `.\gradlew.bat test --offline --no-daemon --tests "*MaskBoxesTest" --tests "*MaskBoxesJsonTest" --tests "*MaskRendererTest"` — Expected: 컴파일 실패.
- [ ] **Step 3: 구현** 위 Interfaces 그대로. 그리기는 `BufferedImage.TYPE_INT_RGB`에 원본을 그리고 `fillRect`.
- [ ] **Step 4: 실행** 같은 명령 — Expected: PASS.
- [ ] **Step 5: 커밋** `git commit -m "feat: mask box combining, json and gray renderer (#99)"`

### Task 3: OCR 읽기와 OCR 네모 찾기

**Files:**
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/mask/OcrWord.java`, `OcrReader.java`, `OcrException.java`, `TesseractOcrReader.java`, `OcrMaskFinder.java`
- Modify: `src/main/resources/application.yaml` (`app.screenshot-mask.tesseract-command: ${TESSERACT_COMMAND:tesseract}`)
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/mask/TesseractOcrReaderTest.java`, `OcrMaskFinderTest.java`

**Interfaces:**
- Consumes: `PersonalInfo.find`, `MaskBox` (Task 1).
- Produces:
  - `record OcrWord(String text, int block, int paragraph, int line, int left, int top, int width, int height)`
  - `interface OcrReader { boolean isAvailable(); List<OcrWord> read(byte[] jpeg); }` — `read` 실패 시 `OcrException`(RuntimeException).
  - `@Component TesseractOcrReader implements OcrReader`: 생성자 `@Value("${app.screenshot-mask.tesseract-command}") String command`. `isAvailable()`는 `<command> --version`을 처음 한 번 실행해 결과를 기억(실행 파일이 없으면 false). `read`는 임시 파일 → `<command> <file> - -l kor+eng --psm 11 tsv`, 20초 제한, `finally`에서 임시 파일 삭제. `static List<OcrWord> parseTsv(String tsv)`: 머리줄 건너뜀, `level == 5`, `conf >= 0`, 글자가 공백이 아닌 행만.
  - `final class OcrMaskFinder`: `static List<MaskBox> find(List<OcrWord> words)` — `(block, paragraph, line)`으로 묶고 줄 안은 `left` 순, 단어 사이 공백 하나로 이어 `PersonalInfo.find`; 걸린 글자 범위에 걸치는 단어들의 위치를 합친 네모(`source = OCR`, `checked = false`, 넓히기 없음). `static boolean hasPersonalInfo(List<OcrWord> words)`.

- [ ] **Step 1: 실패하는 테스트 쓰기**
  - `TesseractOcrReaderTest.parsesWordRowsOnly`: 머리줄 + `level 1`(페이지) 행 + 신뢰도 `-1` 행 + 단어 행 2개(탭 구분 12칸) → 단어 2개, 위치 값이 행과 같음.
  - `TesseractOcrReaderTest.missingCommandIsUnavailable`: `new TesseractOcrReader("no-such-tesseract-xyz").isAvailable() == false`.
  - `OcrMaskFinderTest.emailWordBox`: 한 줄 `["메일", "a@b.co"]`(left 10·80, 너비 60·90) → 네모 하나 `x == 80`, `width == 90`, `kind == EMAIL`.
  - `OcrMaskFinderTest.phoneAcrossWords`: 한 줄 `["010", "1234", "5678"]` → 세 단어를 감싼 네모 하나, `PHONE`.
  - `OcrMaskFinderTest.separateLinesDoNotJoin`: `"010"`은 line 1, `"1234 5678"`은 line 2 → 빈 목록.
  - `OcrMaskFinderTest.hasPersonalInfo`: 메뉴 단어만(`"정기 결제 취소"`) → false, 이메일 단어 → true.
- [ ] **Step 2: 실행** `.\gradlew.bat test --offline --no-daemon --tests "*TesseractOcrReaderTest" --tests "*OcrMaskFinderTest"` — Expected: 컴파일 실패.
- [ ] **Step 3: 구현** 위 Interfaces 그대로. 프로세스는 `ProcessBuilder`(stderr 버림), 표준 출력은 UTF-8로 읽는다. 로그에는 실패 이유 종류만.
- [ ] **Step 4: 실행** 같은 명령 — Expected: PASS.
- [ ] **Step 5: 커밋** `git commit -m "feat: tesseract OCR reader and OCR mask finder (#99)"`

### Task 4: Gemini 개인정보 위치·확인 (`PrivacyBoxClient`)

**Files:**
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/ai/PrivacyBoxClient.java`, `PrivacyBoxException.java`
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/ai/PrivacyBoxClientTest.java`

**Interfaces:**
- Consumes: `MaskBox`, `MaskKind.fromAi`, `MaskSource` (Task 1). 요청·응답 형식은 `OpenAiCompatibleStepParser`의 record(`ChatRequest`, `RequestMessage`, `TextPart`, `ImagePart`, `ImageUrl`, `ChatResponse`)와 `stripCodeFence`를 재사용한다(같은 패키지, 필요하면 접근 범위만 넓힘).
- Produces:
  - `@Component PrivacyBoxClient`: 공개 생성자는 `OpenAiCompatibleStepParser`와 같은 `@Value("${app.ai.*}")` 네 개. 테스트용 package-private 생성자 `(RestClient, JsonMapper, String apiKey, String model, boolean trailingSlash)`.
  - `boolean isAvailable()` — 키가 있으면 true.
  - `List<MaskBox> findBoxes(byte[] jpeg, int width, int height)` — 형식 오류면 한 번 더 요청, 그래도 틀리거나 연결 실패·키 없음이면 `PrivacyBoxException`. `box_2d [ymin,xmin,ymax,xmax]`(0~1000) → `x = floor(xmin*width/1000)`, `y = floor(ymin*height/1000)`, `right = ceil(xmax*width/1000)`, `bottom = ceil(ymax*height/1000)`. `source = AI`.
  - `boolean isPersonal(byte[] cropJpeg)` — 답 `{"personal":false}`일 때만 false. 키 없음·연결 실패·형식 오류는 true. 예외를 던지지 않는다.
  - 프롬프트(system): 스펙 4.2의 "찾을 것"·"가리지 말 것" 목록과 답 형식을 그대로 담는다. 온도 0, `max_tokens` 4000.

- [ ] **Step 1: 실패하는 테스트 쓰기** (`MockRestServiceServer`, `OpenAiCompatibleStepParserTest`의 `chatResponse` 방식)
  - `findBoxesConvertsBox2d`: 답 `{"boxes":[{"kind":"EMAIL","box_2d":[100,200,150,600]}]}`, 그림 500×1000 → `x == 100`, `y == 100`, `width == 200`, `height == 50`, `kind == EMAIL`, `source == AI`. 요청 본문에 `image_url`이 `data:image/jpeg;base64,`로 시작(`jsonPath`).
  - `findBoxesEmptyIsSuccess`: `{"boxes":[]}` → 빈 목록.
  - `rejectsReversedOrOutOfRangeBox`: 첫 답 `[150,200,100,600]`(뒤집힘), 둘째 답 `[0,0,1001,10]`(범위 밖) → `PrivacyBoxException`, 요청 정확히 2번.
  - `retriesOnceThenSucceeds`: 첫 답 `"모르겠어요"`, 둘째 답 정상 → 네모 하나.
  - `serverErrorThrows`: `withServerError()` → `PrivacyBoxException`.
  - `unknownKindBecomesOther`: `"kind":"nickname"` → `OTHER`.
  - `isPersonalOnlyFalseWhenSaysFalse`: `{"personal":false}` → false; `{"personal":true}` → true; `"글"` → true; 서버 오류 → true; 키 빈 클라이언트 → true(요청 없음).
- [ ] **Step 2: 실행** `.\gradlew.bat test --offline --no-daemon --tests "*PrivacyBoxClientTest"` — Expected: 컴파일 실패.
- [ ] **Step 3: 구현** 위 Interfaces 그대로. 로그는 `log.warn("개인정보 위치 응답 형식 오류 ({}번째)", attempt)`처럼 내용 없이.
- [ ] **Step 4: 실행** 같은 명령 — Expected: PASS.
- [ ] **Step 5: 커밋** `git commit -m "feat: Gemini privacy box client (#99)"`

### Task 5: 저장 칸, `ScreenshotMasker`, 뒤에서 처리

**Files:**
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/domain/SubmissionScreenshot.java`
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/repository/SubmissionScreenshotRepository.java`
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/mask/ScreenshotMasker.java`, `ScreenshotMaskView.java`, `MaskEditException.java`, `VerifyResult.java`, `ScreenshotMaskJob.java`
- Modify: `src/main/resources/application.yaml` (`app.screenshot-mask.job-enabled: ${SCREENSHOT_MASK_JOB_ENABLED:true}`), `build.gradle` (test 작업 `environment 'SCREENSHOT_MASK_JOB_ENABLED', 'false'`), `src/main/resources/data-mysql.sql`
- Modify: `docs/superpowers/specs/2026-12-09-screenshot-auto-mask-design.md` 2장 — "칸 추가는 data-mysql.sql에…"를 "칸은 `ddl-auto: update`가 더하고(`mask_attempts`는 `@ColumnDefault("0")`), `data-mysql.sql`은 비어 있는 `mask_status`를 `PENDING`으로 채우는 UPDATE만 둔다"로 고친다.
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/mask/ScreenshotMaskerTest.java` (`@SpringBootTest @Transactional`, `@MockitoBean OcrReader`, `@MockitoBean PrivacyBoxClient`)

**Interfaces:**
- Consumes: Task 1~4 전부.
- Produces:
  - `SubmissionScreenshot` 칸: `maskStatus`(`MaskStatus`, null 허용, `@Enumerated(STRING)` + `@JdbcTypeCode(SqlTypes.VARCHAR)`, `length = 20`), `maskAttempts`(`int`, `@ColumnDefault("0")`, not null), `masksJson`(`@Column(columnDefinition = "TEXT")`). 생성자에서 `PENDING`. 메서드: `MaskStatus effectiveMaskStatus()`(null → PENDING), `void markMasked(String json)`, `void recordMaskFailure(int maxAttempts)`, `void updateMasks(String json)`, `void resetMask(String keptJson)`(PENDING, 시도 0).
  - Repository: `@Query List<Long> findMaskPendingIds(SubmissionStatus status, Pageable page)` — 상태 null 또는 PENDING, 제보 상태 = `status`, id 순.
  - `data-mysql.sql`: `UPDATE submission_screenshot SET mask_status = 'PENDING' WHERE mask_status IS NULL;` (ALTER 아님 → `MysqlSeedScriptTest.seedsGuidesOnlyIntoEmptyTables` 경로로 실행됨).
  - `record ScreenshotMaskView(int order, MaskStatus status, int width, int height, List<MaskBox> boxes, boolean broken)` — `broken`은 JSON이 깨졌을 때 true(이때 `boxes` 빈 목록, 그림은 전체 회색).
  - `enum VerifyResult { REMOVED, KEPT, OCR_UNAVAILABLE }`
  - `MaskEditException(String message)` — RuntimeException, 메시지는 Global Constraints의 더하기 오류 문구.
  - `@Service ScreenshotMasker`:
    - `List<Long> pendingIds(int limit)`
    - `@Transactional void processOne(Long screenshotId)` — 제보가 검토 중이 아니거나 상태가 PENDING이 아니면 아무것도 안 함. OCR(`isAvailable()`일 때만, `OcrException`은 빈 결과) + `findBoxes`. 성공: 기존 `ADMIN` 네모 + `MaskBoxes.combine(ocr, ai, w, h)` → `markMasked`. `PrivacyBoxException`: `recordMaskFailure(3)`.
    - `byte[] maskedImage(Long submissionId, int order)` — PENDING이면 `ResponseStatusException(NOT_FOUND)`, DONE이면 `render`, FAILED·깨짐이면 `fullGray`. 캡처가 없으면 404.
    - `List<ScreenshotMaskView> views(Long submissionId)`, `ScreenshotMaskView view(Long submissionId, int order)`
    - `Map<Integer, byte[]> maskedForAi(Long submissionId)` — DONE이고 안 깨진 캡처만, 순서 번호 → 가린 그림(`LinkedHashMap`, 순서대로).
    - `@Transactional void addManual(Long submissionId, int order, int x, int y, int width, int height)` — DONE일 때만(아니면 409). 검사 실패 `MaskEditException`. `MANUAL`/`ADMIN`.
    - `@Transactional VerifyResult verify(Long submissionId, int order, int index)` — 번호 없음 404, `ADMIN`이거나 `checked`면 409. OCR 없으면 `OCR_UNAVAILABLE`(Gemini 안 부름). 잘라낸 그림에 `OcrMaskFinder.hasPersonalInfo`가 true거나 `OcrException`이면 KEPT, 아니면 `isPersonal`; false면 REMOVED(목록에서 뺌), true면 KEPT. KEPT는 `withChecked()`로 저장.
    - `@Transactional void redetect(Long submissionId, int order)` — `ADMIN` 네모만 남기고 `resetMask`. 깨진 JSON이면 빈 목록으로.
    - `@Transactional void retry(Long submissionId, int order)` — FAILED일 때만(아니면 409) `resetMask(기존 ADMIN 네모)`.
    - 모든 수정: 제보가 검토 중이 아니면 `ResponseStatusException(CONFLICT)`.
  - `@Component ScreenshotMaskJob`: `@ConditionalOnProperty(name = "app.screenshot-mask.job-enabled", havingValue = "true", matchIfMissing = true)`, `@Scheduled(fixedDelay = 60000, initialDelay = 60000)` `void run()` — `pendingIds(3)`마다 `processOne`, 한 장의 RuntimeException은 로그(id만) 남기고 다음 장.

- [ ] **Step 1: 실패하는 테스트 쓰기** (`ScreenshotMaskerTest`, 캡처는 `MaskRendererTest`처럼 만든 단색 JPEG)
  - `processMarksDoneWithCombinedBoxes`: OCR 단어로 이메일 하나 + AI 네모 하나(안 겹침) → DONE, 네모 2개, 시도 0.
  - `processWithoutOcrUsesAiOnly`: `isAvailable() == false` → `read` 안 부름, DONE.
  - `failureCountsAndFailsAtThree`: `findBoxes`가 `PrivacyBoxException` → 1번째 PENDING·시도 1, 3번째 FAILED.
  - `skipsWhenSubmissionNoLongerPending`: 제보 반려 상태(`Submission`의 상태를 바꾸는 기존 메서드 사용) → `findBoxes` 안 부름(`verifyNoInteractions`).
  - `nullStatusIsPending`: `maskStatus`를 JDBC로 NULL로 바꾼 캡처가 `pendingIds`에 나오고 처리됨.
  - `maskedImageByStatus`: PENDING → 404 예외, FAILED → 전체 회색, DONE → 네모 안 회색·밖 원래 색.
  - `brokenMasksJsonRendersFullGray`: DONE + JDBC로 `masks_json = '{oops'` → `maskedImage` 전체 회색, `view().broken() == true`, `maskedForAi`에 빠짐.
  - `addManualValidates`: 밖으로 나감·7px·51번째 → 각 `MaskEditException` 메시지, 정상 → `ADMIN` 네모 추가.
  - `verifyNeedsBothChecks`: (a) OCR 없음 → `OCR_UNAVAILABLE`, 네모 그대로, `isPersonal` 안 부름. (b) OCR이 이메일 단어 → KEPT, `checked == true`. (c) OCR 깨끗 + `isPersonal` true → KEPT. (d) OCR 깨끗 + false → REMOVED, 네모 하나 줄어듦. (e) `ADMIN` 네모 → 409.
  - `adminBoxesSurviveRedetectAndProcessing`: `ADMIN` 네모가 AI 네모와 겹친 DONE → `redetect` 뒤 PENDING이고 `ADMIN` 하나만 → 다시 처리(AI가 같은 자리) 뒤 `ADMIN` 네모가 원래 좌표·출처로 남아 있음.
  - `retryOnlyWhenFailed`: DONE에서 `retry` → 409, FAILED에서 → PENDING·시도 0.
  - `editsRejectedAfterReview`: 반려된 제보에서 `addManual` → 409.
- [ ] **Step 2: 실행** `.\gradlew.bat test --offline --no-daemon --tests "*ScreenshotMaskerTest"` — Expected: 컴파일 실패.
- [ ] **Step 3: 구현** 위 Interfaces 그대로. 처리 순서 결정이 필요한 곳은 위 설명을 따른다.
- [ ] **Step 4: 실행** 같은 명령 + `--tests "*MysqlSeedScriptTest"` — Expected: PASS.
- [ ] **Step 5: 전체 실행** `.\gradlew.bat test --offline --no-daemon` — Expected: 기존 테스트 중 원본 캡처 응답을 기대하는 것(`SubmissionScreenshotFlowTest`의 `/screenshots/2`, `AdminPictureGenerationTest`의 이미지 전달)은 Task 6에서 고친다. 그 밖의 실패는 없어야 한다. 실패 목록을 Task 6 담당자에게 넘긴다.
- [ ] **Step 6: 커밋** `git commit -m "feat: screenshot mask state, masker service and background job (#99)"`

### Task 6: 관리자 캡처 주소·검토 화면·[그림 만들기]

**Files:**
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/controller/AdminSubmissionController.java` (`screenshot`, `generatePicture`, `showDetail`)
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/service/SubmissionService.java` (`generatePicture`, `getScreenshot` 삭제 또는 비공개)
- Modify: `src/main/java/com/whtngml/subscription_cancel_guide/dto/AiStep.java` (필요하면 `AiStep withImage(Integer image)`)
- Modify: `src/main/resources/templates/admin/submission.html`
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/web/SubmissionScreenshotFlowTest.java`, `AdminPictureGenerationTest.java`

**Interfaces:**
- Consumes: `ScreenshotMasker.maskedImage`, `views`, `maskedForAi` (Task 5).
- Produces:
  - `GET /admin/submissions/{id}/screenshots/{order}` → `maskedImage`(PENDING 404), `no-store`, `image/jpeg`.
  - `int SubmissionService.generatePicture(Long id)` — 뺀 캡처 수를 돌려준다. `maskedForAi`의 그림만 `parse`에 넘기고, AI가 돌려준 `image`(보낸 목록 안 1부터 번호)를 원래 순서 번호로 바꾼 뒤 `withScreens`에 넘긴다. `hasScreenshots`는 보낸 그림이 있을 때 true.
  - 모델 `screenshotViews`(`List<ScreenshotMaskView>`). `screenshotOrders`는 그대로 둔다(단계 비교 칸이 씀).
  - 검토 화면: 캡처마다 DONE이면 그림 + "가림 끝 · 네모 N개", PENDING이면 그림 대신 "개인정보 가리는 중", FAILED·깨짐이면 그림 + "자동 가리기 실패". 모두 [가리기 고치기] 링크(`/admin/submissions/{id}/screenshots/{order}/masks`). 단계 비교 칸은 DONE·FAILED일 때만 그림, PENDING이면 "개인정보 가리는 중".
  - [그림 만들기] 성공 문구 뒤에 뺀 캡처가 있으면 " 가리기가 끝나지 않은 캡처 N장은 빼고 만들었어요."를 붙인다.

- [ ] **Step 1: 실패하는 테스트 쓰기 / 기존 테스트 고치기**
  - `SubmissionScreenshotFlowTest`: 제출 직후 `/screenshots/2` → 404, 검토 화면에 "개인정보 가리는 중". `ScreenshotMasker.processOne`(가짜 OCR·Gemini로 DONE) 뒤 → 200, `image/jpeg`, `Cache-Control`에 `no-store`, 본문이 원본 바이트와 다름(`assertFalse(Arrays.equals(...))`, 네모가 있으므로). 화면에 "가림 끝 · 네모 1개"와 [가리기 고치기] 링크.
  - `AdminPictureGenerationTest.sendsOnlyMaskedDoneScreenshots`: 캡처 3장 중 1·3번 DONE, 2번 PENDING → `parse`에 그림 2장(각각 `maskedImage`와 같은 바이트), 결과 단계 `image` 2(=보낸 둘째)가 원래 순서 3으로 저장, flash에 "가리기가 끝나지 않은 캡처 1장은 빼고 만들었어요."
  - 기존 `AdminPictureGenerationTest`의 이미지 전달 검증(`argThat(images -> …)`)은 DONE 처리 뒤의 가린 그림 기준으로 고친다.
- [ ] **Step 2: 실행** `.\gradlew.bat test --offline --no-daemon --tests "*SubmissionScreenshotFlowTest" --tests "*AdminPictureGenerationTest"` — Expected: FAIL.
- [ ] **Step 3: 구현** 위 Interfaces 그대로.
- [ ] **Step 4: 실행** 전체 `.\gradlew.bat test --offline --no-daemon` — Expected: 모두 PASS.
- [ ] **Step 5: 커밋** `git commit -m "feat: admin sees only masked screenshots and AI gets masked images (#99)"`

### Task 7: 가리기 고치기 화면

**Files:**
- Create: `src/main/java/com/whtngml/subscription_cancel_guide/controller/AdminScreenshotMaskController.java`
- Create: `src/main/resources/templates/admin/screenshot-masks.html`
- Create: `src/main/resources/static/js/screenshot-mask-editor.js`
- Modify: `src/main/resources/static/css/compact-pages.css`, `templates/fragments/layout.html`(v=40), `static/service-worker.js`(v44)
- Test: `src/test/java/com/whtngml/subscription_cancel_guide/web/AdminScreenshotMaskTest.java`

**Interfaces:**
- Consumes: `ScreenshotMasker.view`, `addManual`, `verify`, `redetect`, `retry`, `VerifyResult`, `MaskEditException` (Task 5).
- Produces (모두 `@RequestMapping("/admin/submissions/{id}/screenshots/{order}/masks")`, `adminMenu = "submissions"`, POST 뒤 고치기 화면으로 redirect + flash `message`/`error`):
  - `GET` → `admin/screenshot-masks`, 모델 `submission`, `view`.
  - `POST /add` (`x`, `y`, `width`, `height` int) → "네모를 더했어요." 또는 `MaskEditException` 메시지(error).
  - `POST /{index}/verify` → `VerifyResult`별 문구(REMOVED는 message, 나머지는 error).
  - `POST /redetect`, `POST /retry` → "자동으로 다시 찾을게요. 1~2분 뒤 새로고침해 주세요."
  - 화면:
    - DONE: 그림(`/admin/submissions/{id}/screenshots/{order}?v=<네모 개수와 시각>`)을 감싼 `div.mask-canvas`(position: relative) 안에 네모마다 `div.mask-box`를 퍼센트 위치로 두고 이름표 "`kind.label` · `source.label`". 아래 목록에 네모마다 이름표와, `OCR`·`AI`이고 `checked == false`일 때만 [개인정보 아님 확인 요청] 폼 버튼. `checked`면 "확인함: 개인정보로 보임".
    - 끌어서 그리기 안내 "그림 위를 끌어서 가릴 곳을 더하세요" + 숨은 폼(`x`,`y`,`width`,`height`). JS가 화면 좌표를 그림 실제 픽셀로 바꿔(`naturalWidth/clientWidth`) 채우고 보낸다. 포인터 이벤트(마우스·터치 공통).
    - [자동으로 다시 찾기] 폼 + 안내 문구(Global Constraints). DONE·FAILED·깨짐일 때 보인다.
    - PENDING: "개인정보 가리는 중"만, 그림·버튼 없음.
    - FAILED: 전체 회색 그림, "자동 가리기 실패", [다시 시도]. 더하기·확인 요청 없음.
    - 깨짐: 전체 회색 그림 + [자동으로 다시 찾기]만.
  - "← 제보로 돌아가기" 링크.

- [ ] **Step 1: 실패하는 테스트 쓰기** (`@SpringBootTest @AutoConfigureMockMvc @Transactional @WithMockUser(roles = "ADMIN")`, 가짜 OCR·Gemini, 다른 관리자 테스트의 역할 이름을 따른다)
  - `doneShowsBoxesAndVerifyOnlyForAuto`: AI 네모 1 + ADMIN 네모 1 → 화면에 이름표 두 개, verify 폼 action은 `/masks/0/verify` 하나뿐.
  - `addBoxRedirectsWithMessage`: POST `/add` 정상 → redirect, flash "네모를 더했어요.". 7px → flash error "네모가 너무 작아요. 8px 이상으로 그려 주세요.".
  - `verifyRemovedAndKept`: 결과별 flash 문구 확인(REMOVED·KEPT·OCR_UNAVAILABLE).
  - `verifyUnknownIndexIs404`: `/masks/5/verify` → 404.
  - `pendingShowsNoImage`: 화면에 "개인정보 가리는 중", `<img`·`/add` 없음.
  - `failedShowsRetryOnly`: "자동 가리기 실패", `/retry` 폼 있음, `/add` 없음.
  - `postsNeedCsrf`: CSRF 없이 POST `/add` → 403.
  - `reviewedSubmissionIs409`: 반려된 제보에 POST `/add` → 409.
- [ ] **Step 2: 실행** `.\gradlew.bat test --offline --no-daemon --tests "*AdminScreenshotMaskTest"` — Expected: FAIL.
- [ ] **Step 3: 구현** 위 Interfaces 그대로. CSS는 기존 `.screenshot-comparison`·`design.md` 기준을 따른다(375px에서 가로 넘침 없음).
- [ ] **Step 4: 실행** 전체 `.\gradlew.bat test --offline --no-daemon` — Expected: PASS.
- [ ] **Step 5: 화면 확인** 로컬 서버(`local-test`) 또는 인계 문서의 "서버 없이 확인" 방법으로 Playwright + Chrome: 고치기 화면 1440px·375px, 끌어서 네모 더하기 → 새 네모가 보임, 콘솔 오류 0건.
- [ ] **Step 6: 커밋** `git commit -m "feat: admin screenshot mask editor (#99)"`

### Task 8: 배포 준비·실제 Gemini 확인·인계·PR

**Files:**
- Modify: `Dockerfile` (실행 단계 `RUN apt-get update && apt-get install -y --no-install-recommends tesseract-ocr tesseract-ocr-kor tesseract-ocr-eng && rm -rf /var/lib/apt/lists/*`)
- Modify: `docs/superpowers/handoff-2026-11-25.md` ("이어서 하기"의 최근 완료·다음 할 일·주의점), `docs/superpowers/specs/2026-12-08-guide-picture-design.md` 7장(5단계를 5a 완료 / 5b 남음으로)
- 임시(커밋하지 않음): `src/test/java/com/whtngml/subscription_cancel_guide/ai/PrivacyBoxLiveTest.java`

- [ ] **Step 1: 실제 Gemini 임시 테스트** — `@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")`. Java2D로 720×1280 가상 앱 화면 JPEG(위 "계정", 가짜 이름 "홍길동", 이메일 "hong.test@example.com", 전화 "010-1234-5678", 메뉴 "결제 정보"·"정기 결제 취소")을 만들어 `findBoxes` → 이름·이메일·전화 글자 위치를 네모가 덮고, "정기 결제 취소" 위치와 겹치지 않음. `isPersonal`: "정기 결제 취소" 잘라낸 그림 → false, 이메일 잘라낸 그림 → true. 키는 `[Environment]::GetEnvironmentVariable('GEMINI_API_KEY','User')`로 읽어 환경변수로만 넘기고 출력하지 않는다. 결과(통과 여부·걸린 시간)를 기록하고 파일을 지운다. 기대와 다르면 프롬프트를 고쳐 다시 시험하고, 고친 프롬프트는 Task 4 테스트로 다시 확인한다.
- [ ] **Step 2: Dockerfile 수정** 위 내용.
- [ ] **Step 3: 전체 테스트** `.\gradlew.bat test --offline --no-daemon` — Expected: PASS(개수 기록).
- [ ] **Step 4: 인계 문서·상위 설계 7장 고치기**
- [ ] **Step 5: 커밋** `git add Dockerfile docs/superpowers/handoff-2026-11-25.md docs/superpowers/specs/2026-12-08-guide-picture-design.md`, `git commit -m "chore: install tesseract and update handoff for screenshot masking (#99)"`
- [ ] **Step 6: 사용자에게 허락받고** push → PR(본문 `Closes #99`) → 머지(merge commit).
- [ ] **Step 7: 배포 확인** `railway deployment list --service app`, 시작 로그 `Started Subscription`. 운영에서 개인정보 없는 가상 캡처로 제보 1건 → 1~2분 뒤 관리자 화면에서 "가림 끝"·고치기 화면 확인(OCR이 실제로 돌았는지는 OCR 네모 또는 확인 요청이 `OCR_UNAVAILABLE`이 아닌지로 본다) → 반려해서 캡처 삭제.
