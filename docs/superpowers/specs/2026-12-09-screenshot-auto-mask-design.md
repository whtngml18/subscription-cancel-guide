# 제보 캡처 개인정보 자동 가리기 설계 (그림 5a단계, 이슈 #99)

상위 설계: `2026-12-08-guide-picture-design.md` 5.4장·7장 5단계. 5단계를 둘로 나눈다.
- **5a(이 문서):** 제보 캡처의 개인정보를 서버가 자동으로 가리고, 관리자는 가린 그림만 본다.
- **5b(다음 이슈):** 캡처 위 누를 곳 표시, 안내용 새 이미지, 안내 글에 "실제 화면 캡처 · 개인정보는 가렸어요" 표시.

## 1. 목적

지금은 제보 캡처를 원본 그대로 저장하고 관리자가 원본을 본다. 관리자(운영자)도 제보자의 개인정보를 보지 않도록, 서버가 캡처를 받은 뒤 개인정보를 자동으로 찾아 가리고 관리자 화면에는 가린 그림만 보낸다.

사용자 결정(2026-12-09):
- 서버가 **자동으로** 찾아 가린다. 찾는 방법은 **OCR(tesseract) + Gemini 둘 다**.
- **원본은 서버에만** 둔다. 화면에는 늘 가린 그림만 보낸다(원본 주소 없음).
- 자동 가리기는 **제출과 따로, 1분마다 뒤에서** 처리한다. 제보자는 기다리지 않는다.
- 가리는 방식은 **회색 네모로 완전히 덮기**(흐림·모자이크 아님).
- 관리자는 **더 가릴 수만** 있다. 다시 보이게 하는 것은 **서버가 다시 확인해 OCR·Gemini 모두 개인정보가 아니라고 할 때만**이다. 관리자가 원본을 직접 여는 길은 없다.
- 자동 가리기가 끝내 실패하면 **[다시 시도]만** 있다. 그 캡처는 전체를 가린 채로 둔다.

한계: 자동으로 **놓친** 개인정보는 가린 그림에도 보인다. 관리자가 발견하면 바로 네모를 더해 덮는다.

## 2. 저장

`SubmissionScreenshot`(표 `submission_screenshot`)에 칸을 더한다.

| 칸 | 내용 |
|---|---|
| `mask_status` | `PENDING`(가리기 전) / `DONE`(가림 끝) / `FAILED`(자동 가리기 실패). VARCHAR(20), `@JdbcTypeCode(SqlTypes.VARCHAR)` |
| `mask_attempts` | 자동 가리기 시도 횟수 (int, 기본 0) |
| `masks_json` | 가릴 네모 목록 JSON (TEXT) |

- 네모 하나: `x`, `y`, `width`, `height`(저장된 JPEG 픽셀 기준, 최대 1280px), `kind`(아래 종류), `source`(`OCR` / `AI` / `ADMIN`), `checked`(개인정보 아님 확인을 이미 요청해 거절된 네모면 true).
- `kind`: `EMAIL`(이메일), `PHONE`(전화번호), `CARD`(카드·계좌 번호), `NAME`(이름·닉네임·아이디), `ADDRESS`(주소), `BIRTH`(생년월일), `PHOTO`(프로필 사진·얼굴), `OTHER`(그 밖의 개인정보), `MANUAL`(관리자가 직접).
- 운영 DB의 기존 캡처는 `mask_status`가 비어 있다. 비어 있으면 `PENDING`으로 본다. 칸은 `ddl-auto: update`가 더하고(`mask_attempts`는 `@ColumnDefault("0")`), `data-mysql.sql`은 비어 있는 `mask_status`를 `PENDING`으로 채우는 UPDATE만 둔다(다시 실행해도 안전).
- 지우는 규칙(승인·반려·30일)은 그대로다. 원본과 네모 목록이 한 행이라 함께 지워진다.

## 3. 흐름

1. **제출:** 지금처럼 정규화한 원본 JPEG를 저장하고 `mask_status = PENDING`.
2. **뒤에서 처리 (`ScreenshotMaskJob`):** `@Scheduled` 1분 간격(앞 실행이 끝난 뒤 1분). 검토 중(`PENDING`) 제보의 `PENDING` 캡처를 최대 3장 꺼내 한 장씩 처리·저장한다.
   - 성공: 네모 목록 저장, `DONE`.
   - 실패: `mask_attempts + 1`. 3이 되면 `FAILED`.
   - 검토가 끝난 제보의 캡처는 처리하지 않는다.
3. **관리자가 볼 때:** `/admin/submissions/{id}/screenshots/{order}`는 서버가 그때 회색 네모를 칠한 JPEG를 보낸다.
   - `DONE`: 네모를 칠한 그림.
   - `PENDING`: 그림 대신 화면에 "개인정보 가리는 중"(이미지 주소는 404).
   - `FAILED`: 전체가 회색인 그림.
4. **[그림 만들기]:** `DONE` 캡처의 가린 그림만 Gemini로 보낸다. `PENDING`·`FAILED` 캡처는 빼고, 뺀 캡처가 있으면 화면에 알린다. 단계의 캡처 번호(`image`)는 원래 순서 번호를 그대로 쓴다.

## 4. 개인정보 찾기

구성 요소 (모두 `service` 또는 `ai` 패키지, 인터페이스 뒤에 두어 테스트에서 가짜로 바꾼다):

| 이름 | 하는 일 |
|---|---|
| `PersonalInfo.find(text)` | 이메일·휴대폰(01x)·13자리 이상 숫자의 **글자 범위와 종류**를 돌려준다. 기존 `contains`는 그대로 |
| `OcrReader` / `TesseractOcrReader` | 이미지 → 단어 목록(글자, 줄 번호, 위치). tesseract가 없으면 `isAvailable() == false` |
| `OcrMaskFinder` | 단어를 줄 단위로 이어 `PersonalInfo.find`로 찾고, 걸린 글자의 단어 위치를 합쳐 네모로 만든다 |
| `PrivacyBoxClient` (Gemini) | 캡처 한 장 → 개인정보 네모 목록. 잘라낸 부분 → "개인정보 있음/없음" |
| `MaskBoxes` | 넓히기·자르기·합치기 |
| `ScreenshotMasker` | 위를 묶어 한 장을 처리하고, 가린 그림을 만든다 |

### 4.1 OCR

- 캡처를 임시 파일로 저장하고 `tesseract <파일> - -l kor+eng --psm 11 tsv`를 실행한다. 한 장 20초 제한. 임시 파일은 `finally`에서 지운다.
- TSV의 단어 행(`level 5`, 신뢰도 0 이상, 글자 있음)을 `block·par·line` 번호로 묶어 줄을 만든다. 줄 글자는 단어 사이에 공백 하나.
- `PersonalInfo.find`로 걸린 글자 범위에 걸치는 단어들의 위치를 합쳐 네모 하나(`source = OCR`).
- tesseract 실행 파일이 없거나 실행이 실패하면 OCR 결과는 비어 있는 것으로 보고 로그(개수·이유 종류만)를 남긴다. 자동 가리기 성공 여부는 Gemini가 정한다.

### 4.2 Gemini

- 기존 OpenAI 호환 AI 설정(`app.ai.*`: 주소·키·모델)과 `OpenAiCompatibleStepParser`와 같은 호출 방식을 쓴다. 온도 0.
- **찾기 요청:** 캡처 한 장. 답 형식: `{"boxes":[{"kind":"EMAIL","box_2d":[ymin,xmin,ymax,xmax]}]}`, 좌표는 0~1000 비율. 서버가 픽셀로 바꾼다.
  - 찾을 것: 사람 이름·닉네임·아이디, 이메일, 전화번호, 주소, 생년월일, 카드·계좌 번호(끝 4자리만 보여도), 프로필 사진·얼굴.
  - 가리지 말 것: 메뉴·버튼 이름, 서비스 이름, 요금제 이름, 가격, 날짜, 앱 안내 문구.
  - 형식이 틀리면 한 번 더 요청한다. 그래도 틀리면 그번 시도 실패.
- **확인 요청(4.4):** 잘라낸 부분 한 장. 답 형식: `{"personal":true|false}`. 형식이 틀리거나 응답이 없으면 "개인정보 있음"으로 본다.
- 키가 없으면 찾기는 실패로 친다(3번이면 `FAILED`).

### 4.3 합치기 (`MaskBoxes`)

- OCR·Gemini 네모를 모두 쓴다. 네모마다 사방 6px 넓히고 그림 밖은 자른다.
- 두 네모가 겹친 넓이가 작은 네모의 절반 이상이면 둘을 감싸는 네모 하나로 합친다. 종류는 Gemini 쪽, 출처는 `AI`.
- 너비나 높이가 8px 미만이면 버린다(넓힌 뒤 기준).

### 4.4 개인정보 아님 확인 (네모 빼기)

- 대상: `source`가 `OCR`·`AI`이고 `checked == false`인 네모. `ADMIN` 네모는 뺄 수 없다.
- 네모를 사방 12px 넓혀 원본에서 잘라낸다.
  - OCR: 잘라낸 부분을 읽어 `PersonalInfo.find` 결과가 없어야 한다. tesseract가 없으면 **거절**.
  - Gemini: `personal == false`여야 한다.
- 둘 다 통과하면 네모를 뺀다. 하나라도 걸리면 그대로 두고 `checked = true`, "개인정보로 보여서 가린 채로 둘게요".

## 5. 관리자 화면

### 5.1 검토 화면 (`admin/submission.html`)

- 캡처 목록과 단계별 캡처 비교 칸은 가린 그림을 보여 준다.
- 캡처마다 상태: "가림 끝 · 네모 N개" / "개인정보 가리는 중" / "자동 가리기 실패". 각 캡처에 [가리기 고치기] 링크.
- [그림 만들기]에서 뺀 캡처가 있으면 "가리기가 끝나지 않은 캡처 N장은 빼고 만들었어요".

### 5.2 가리기 고치기 화면 (`GET /admin/submissions/{id}/screenshots/{order}/masks`)

- 가린 그림 위에 네모마다 테두리와 이름표(HTML, 퍼센트 위치)를 겹친다. 예: "이메일 · AI", "직접".
- **네모 더하기** `POST .../masks/add` (`x`, `y`, `width`, `height`): 그림 위를 끌어서 그리면 JavaScript가 폼 값을 채워 보낸다. `kind = MANUAL`, `source = ADMIN`.
- **개인정보 아님 확인 요청** `POST .../masks/{index}/verify`: 네모 목록의 폼 버튼(JavaScript 없이 동작).
- **자동으로 다시 찾기** `POST .../masks/redetect`: `OCR`·`AI` 네모를 지우고 `PENDING`, 시도 0. **`ADMIN` 네모는 남긴다.** 다시 찾는 동안은 `PENDING`이라 그림이 보이지 않는다.
- **다시 시도** (`FAILED`일 때만) `POST .../masks/retry`: `PENDING`, 시도 0.
- 검사: 네모는 그림 안, 8px 이상, 한 장 최대 50개. 검토가 끝난 제보는 409.
- 처리 후 고치기 화면으로 돌아온다(PRG). 확인 요청 결과는 알림 문구로.

### 5.3 그림 만들기

- 원본을 읽어 회색(`#9AA0A6`) 네모를 칠해 JPEG로 보낸다. 그림 안에 글씨를 쓰지 않는다(운영 JRE에 한국어 글꼴이 없을 수 있음).
- `FAILED`는 같은 크기의 전체 회색 그림.
- 응답 헤더 `Cache-Control: no-store`(네모를 더한 뒤 예전 그림이 남지 않게, 개인정보가 캐시에 남지 않게).

## 6. 보안

- 새 주소는 모두 `/admin` 아래: 관리자 로그인과 CSRF 검사를 그대로 받는다.
- 원본 JPEG를 그대로 응답하는 코드 경로를 없앤다.
- 로그에 OCR 글자, Gemini 답 내용, 좌표를 남기지 않는다. 상태·개수·HTTP 코드만.
- 네모 좌표는 서버에서 다시 검사한다.

## 7. 배포

- `Dockerfile` 실행 단계: `apt-get install -y --no-install-recommends tesseract-ocr tesseract-ocr-kor tesseract-ocr-eng`, 목록 캐시 삭제.
- 실행 파일 경로 설정 `app.screenshot-mask.tesseract-command`(기본 `tesseract`).
- 배포 뒤 확인: 운영 앱 시작 로그, 운영 서버에서 개인정보 없는 가상 캡처로 제보 → 1~2분 뒤 가림 확인 → 반려(캡처 삭제).

## 8. 테스트

TDD: 테스트를 먼저 쓰고 실패를 확인한 뒤 구현한다.

- `PersonalInfo.find`: 위치·종류, "고객센터 1588-0000"·"1:1 문의"는 안 걸림.
- `OcrMaskFinder`: TSV 예시에서 이메일·전화 네모 위치, 여러 단어에 걸친 번호.
- `TesseractOcrReader`: 실행 파일이 없을 때 `isAvailable() == false`, TSV 읽기.
- Gemini 답 읽기: `box_2d` → 픽셀, 틀린 형식 거절, 확인 답 형식 오류는 "있음".
- `MaskBoxes`: 넓히기, 자르기, 합치기, 작은 네모 버리기.
- 가린 그림: 네모 안 픽셀은 회색, 밖은 원래 그대로(픽셀 비교). `FAILED`는 전체 회색.
- `ScreenshotMaskJob`: 가짜 OCR·Gemini로 `PENDING → DONE`, 3번 실패 → `FAILED`, 검토 끝난 제보 건너뜀, 비어 있는 상태는 `PENDING`.
- 관리자 컨트롤러: 원본 응답 없음, `PENDING` 404, `FAILED` 전체 회색, 더하기 검사, 확인 요청은 둘 다 통과할 때만 빠짐, tesseract 없으면 거절, `ADMIN` 네모는 확인 요청 불가, 다시 찾기 뒤 `ADMIN` 네모 유지, 검토 끝난 제보 409.
- [그림 만들기]: Gemini에 가린 그림만, `PENDING`·`FAILED` 제외.
- `MysqlSeedScriptTest`: 칸 추가 문장 재실행 안전.
- 실제 Gemini 임시 테스트(`@EnabledIfEnvironmentVariable`, 저장소에 남기지 않음): 가짜 이름·이메일·전화번호가 든 가상 앱 화면 JPEG에서 네모가 덮는지, 메뉴 버튼은 남는지, 확인 요청이 버튼 글씨는 "없음", 이메일은 "있음"인지.
- Playwright: 검토 화면·고치기 화면(데스크톱·375px), 끌어서 네모 더하기.

## 9. 하지 않는 것

- 누를 곳 표시, 안내용 새 이미지, 안내 글의 실제 캡처(5b).
- 제보 화면에서 제보자가 직접 가리기.
- 가린 그림을 저장해 두기(볼 때마다 만든다).
