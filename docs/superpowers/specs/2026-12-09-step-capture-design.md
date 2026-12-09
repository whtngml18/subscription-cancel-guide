# 안내 단계에 실제 캡처 보여 주기 설계 (그림 5b단계, 이슈 #102)

상위 설계: `2026-12-08-guide-picture-design.md` 5.4장·7장 5단계. 5a(제보 캡처 개인정보 자동 가리기, #99)가 만든 가린 캡처를 공개 안내에 쓴다.

## 1. 목적

그림(화면 명세)은 예시라서 실제 화면과 다를 수 있다. 제보 캡처가 있으면 개인정보를 가린 **실제 화면**에 누를 곳을 표시해 보여 주면 사용자가 더 쉽게 따라 한다.

사용자 결정(2026-12-09):
- 관리자는 **제보 검토 화면에서, 승인하기 전에** 단계마다 "이 캡처로 보여 주기"를 정한다(승인·반려 때 원본 캡처가 지워지므로).
- **서비스 해지 안내와 결제처 안내 둘 다** 쓴다.
- 결제처 화면(예: Google Play 정기 결제 목록)에 보이는 **다른 구독 서비스 이름은 자동으로 가리지 않는다**. 개인정보(5a 기준)만 가린다. 관리자는 5a 고치기 화면에서 언제든 네모를 더할 수 있다.
- 누를 곳은 **관리자가 캡처 위를 끌어서 직접 그린다**(자동 제안 없음).
- 공개 안내에 나가므로 관리자가 **"개인정보를 모두 가렸어요"를 직접 체크**해야 쓸 수 있다.

## 2. 흐름

안내용 이미지는 **승인하는 순간** 만든다. 검토 중에는 계획만 적어 두므로 반려되거나 쓰지 않은 단계 때문에 이미지가 남지 않는다.

1. **검토 중:** "AI가 나눈 단계"에서 캡처(`image`)가 붙어 있고 그 캡처의 가리기가 끝난(`DONE`, 목록 정상) 단계에 [이 캡처로 보여 주기]. 화면 `/admin/submissions/{id}/steps/{index}/capture`에서 가린 캡처 위를 끌어 누를 곳을 그리고, 확인 체크 후 저장한다. 저장하면 제보의 AI 단계 JSON 그 단계에 계획(3장)을 붙인다. 미리보기는 서버가 그때그때 만든다(가린 그림 + 누를 곳 테두리).
2. **[그림 만들기] 다시 하기:** AI 단계가 새로 만들어지므로 계획도 사라진다. 버튼 옆에 미리 알린다. AI 답에 `capture`가 들어 있어도 서버가 버린다(계획은 관리자만 만든다).
3. **승인(단계 가져오기 체크):** 계획이 붙은 단계마다
   - 캡처가 아직 `DONE`이고 목록이 정상이며, 판 번호(`SubmissionScreenshot.version`)가 계획의 것과 같으면 이미지를 만들어 `guide_capture`에 저장하고 단계에 번호를 붙인다.
   - 하나라도 다르면 그 단계는 캡처 없이(지금 그림으로) 들어가고 "캡처 N개는 다시 확인이 필요해서 빼고 승인했어요"를 알린다.
   - 그다음 지금처럼 원본 캡처를 지운다.
4. **안내 화면:** 단계에 캡처가 있으면 그림 대신 `/captures/{번호}` 이미지와 "실제 화면 캡처 · 개인정보는 가렸어요".
5. **승인 뒤 고치기:** 단계 수정 화면에서 [캡처 빼고 그림으로 보여 주기]만 가능(새 캡처·누를 곳 이동은 원본이 없어 불가).

## 3. 저장

### 3.1 `guide_capture` (새 표, `GuideCapture`)

| 칸 | 내용 |
|---|---|
| `id` | 번호 |
| `data` | 안내용 JPEG (`@Lob`, 최대 5MB) |
| `created_at` | 만든 때 |

원본 캡처와 달리 승인·반려 때 지우지 않는다. 안 쓰게 되면 지운다(6장).

### 3.2 단계에 붙이는 값

- **서비스 해지 안내:** `GuideStep.captureId`(Long, null 허용, 칸 `capture_id`). `GuideStepForm.captureId`로 넘긴다. 단계 수정 폼은 이 값을 바꾸지 않는다(빼기는 별도 버튼).
- **AI 단계 JSON (`AiStep.capture`, 새 칸 `StepCapture`):**
  - 검토 중(제보의 `ai_steps_json`): `{"plan":{"order":2,"x":..,"y":..,"width":..,"height":..,"version":3}}`
  - 공개 결제처 안내(`payment_guide.illustration_json`): `{"id":17}`
  - `PaymentGuideService.publishReport`는 지금 캡처 번호·검토 메모를 빼듯이 계획을 빼고 만든 이미지 번호만 남긴다.
  - JSON이 틀리면 그 단계의 `capture`만 null로 읽는다(`ScreenSpec.Lenient`와 같은 방식).

## 4. 구성 요소

| 이름 | 하는 일 |
|---|---|
| `GuideCapture`, `GuideCaptureRepository` | 3.1 |
| `StepCapture` (dto) | `plan`(`StepCapturePlan`: order·x·y·width·height·version) 또는 `id` |
| `MaskRenderer.renderWithTarget(jpeg, boxes, target)` | 가린 그림 + 누를 곳 테두리(색 `#E8590C`, 두께 6px, 네모 바깥쪽으로, 글씨 없음) |
| `StepCaptureService` | 계획 저장·검사, 미리보기, 승인 때 이미지 만들기, 빼기·정리 |
| `AdminStepCaptureController` | `GET/POST /admin/submissions/{id}/steps/{index}/capture`, `GET .../capture/preview`, `POST .../capture/remove`(계획 빼기) |
| `CaptureController` | 공개 `GET /captures/{id}` (`image/jpeg`, `Cache-Control: public, max-age=31536000, immutable`) |
| `fragments/steps :: picture` | `step.captureId`가 있으면 캡처 이미지 |

## 5. 검사

- 누를 곳: 그림 안, 너비·높이 8px 이상, 단계마다 하나.
- "개인정보를 모두 가렸어요" 체크가 없으면 저장하지 않는다.
- 캡처가 `DONE`이 아니거나 목록이 깨졌거나 검토가 끝난 제보면 409. 단계 번호·캡처가 없으면 404.
- 같은 캡처를 여러 단계에서 써도 된다(단계마다 누를 곳이 다르다).
- 한국어 문구:
  - 저장: "이 단계는 실제 캡처로 보여 줘요. 승인할 때 안내용 이미지가 만들어져요."
  - 체크 없음: "개인정보를 모두 가렸는지 확인해 주세요."
  - 누를 곳 없음·작음: "누를 곳을 그림 위에 끌어서 그려 주세요."
  - 승인 때 뺌: "캡처 N개는 가린 곳이 바뀌어 다시 확인이 필요해서 빼고 승인했어요."
  - 빼기: "캡처를 빼고 그림으로 보여 줘요."
  - 안내 화면 표시: "실제 화면 캡처 · 개인정보는 가렸어요"
  - 이미지 설명(alt): "실제 화면 캡처. {화면 이름} 화면에서 {버튼}을(를) 누르세요"

## 6. 정리 (안 쓰는 이미지 지우기)

- `GuideAdminService.replaceSteps`(승인 때 단계 통째로 바꾸기): 이전 단계들의 `captureId` 중 새 단계에 없는 것을 지운다.
- `GuideAdminService.deleteStep`, `deleteSubscription`: 그 단계(들)의 캡처를 지운다.
- 단계 수정 화면 [캡처 빼고 그림으로 보여 주기]: `captureId`를 비우고 이미지를 지운다.
- `PaymentGuideService.publishReport`(덮어쓰기): 이전 `illustration_json`의 캡처 번호 중 새 것에 없는 것을 지운다.
- `PaymentGuideService.save`(관리 화면 저장 때 빠진 줄을 지움)·`GuideAdminService.deleteSubscription`: 지워지는 결제처 안내의 `illustration_json` 캡처 번호를 지운다. (`save`는 그림을 바꾸지 않으므로 남는 안내의 캡처는 그대로다.)

## 7. 보안

- 공개 `/captures/{id}`에는 승인 때 만든 가린 이미지만 있다. 원본과 검토 중 미리보기는 `/admin` 아래에만 있다.
- 이미지 번호는 이어지는 숫자지만 모두 공개 안내에 실린 이미지다.
- 승인 때 판 번호가 다르면 이미지를 만들지 않는다(관리자가 확인한 그림과 달라졌으므로).

## 8. 배포

- `guide_capture` 표와 `guide_step.capture_id` 칸은 `ddl-auto: update`가 만든다. 기존 단계는 비어 있어 지금 그림 그대로다.
- `payment_guide.illustration_json`은 이미 MEDIUMTEXT.

## 9. 테스트

- 계획 저장 검사(5장 각 경우), 계획이 AI 단계 JSON에 들어가는지, [그림 만들기] 뒤 사라지는지, AI 답의 `capture`는 버리는지.
- `renderWithTarget`: 네모 안 회색, 누를 곳 테두리 색, 원본과 다름.
- 승인: 서비스 단계 `capture_id`와 `/captures/{id}` 200(원본과 다름), 결제처 JSON에 `{"id":..}`만, 판 번호가 다르면 빠지고 알림, 원본 캡처 삭제.
- 정리: 6장 각 경우 뒤 안 쓰는 `guide_capture`가 없는지.
- 안내 화면: 캡처 단계에 이미지·문구·alt, 캡처 없는 단계는 지금 그림.
- 단계 수정 폼 저장 뒤에도 `captureId` 유지, [캡처 빼기] 뒤 비워짐.
- Playwright: 캡처로 보여 주기 화면에서 끌어 그리기, 안내 화면 1440px·375px.

## 10. 하지 않는 것

- 다른 구독 이름 자동 가리기, 누를 곳 자동 제안, 승인 뒤 새 캡처 붙이기, 결제처 안내 관리 화면의 [캡처 빼기].
