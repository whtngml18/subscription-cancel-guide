# Design QA — 확정 화면 반영

## Reference and scope

- Obsidian vault: `토바기/화면 디자인 확정안`
- Compared sources: `03-main-three-column.png`, `09-detail-cancel-pc-full.png`, `11-detail-refund-notice-sections.png`, `21-my-subscriptions-dashboard.png`
- Viewport: desktop 1440 × 900. Mobile is deferred per the approved design decisions.

## Rendered screens

| Screen | Current capture | Result |
|---|---|---|
| Service catalog | `.design/confirmed-web-implementation/screenshots/services-final.png` | Pass: left category rail, search, sort tags, three service cards per row, logo/name/difficulty/price status hierarchy. |
| Service detail — cancel | `.design/confirmed-web-implementation/screenshots/guide-cancel-final.png` | Pass: service and plan area, merchant row, cancel/refund tabs, left PC/mobile payment route list, route-specific instructions, vertically grouped notices, feedback and correction link. |
| Service detail — refund | `.design/confirmed-web-implementation/screenshots/guide-refund-final.png` | Pass: separate refund tab and before/refund caution/after sections. Google Play selection shows the official refund link. |
| My subscriptions sample | `.design/confirmed-web-implementation/screenshots/my-subscriptions-demo-filled-final.png` | Pass for the approved dashboard composition: monthly total and next payment sidebar, active/ended list controls, payment rows, per-service alerts, and single-service analysis. This is a browser-only sample, not saved account data. |

## Checks

- `./gradlew.bat processResources compileJava --offline --console=plain` — passed.
- Playwright rendered the cancel and refund detail states, selected Google Play, and confirmed that the refund tab, route state, grouped notice section, and official refund link update.
- Playwright rendered the service catalog and populated subscription sample at the reference viewport.
- The authenticated `/my/subscriptions` template now uses the approved dashboard structure and retains real CRUD routes. OAuth credentials are not configured for this preview, so the private route itself could not be rendered with a signed-in session; the public sample page was used for the visual comparison.
- The detail step panels reuse the existing explanatory wireframes. They are not verified service screenshots; actual image assets and route-specific guide records should replace the generic placeholder state as they become available.
- Official service prices are not invented. Melon currently shows “가격을 아직 확인하지 못했어요” because no verified plan exists in the local seed data.

## Final result: blocked

The accessible desktop screens match the approved structure. Final end-to-end visual sign-off is blocked only on a signed-in rendering of the real dashboard and verified service-specific plan/guide image data.

## 2026-12-03 첨부 스크린샷 대조

- 비교 대상은 사용자가 첨부한 서비스 찾기 1장과 계산기·내 구독·추천 6장이다. 1440 × 900 데스크톱에서 실제 서비스 찾기, 계산기와 로컬 로그인한 내 구독 화면을 대조했다.
- 서비스 찾기: 검색창 위치·너비, 목록 제목과 정렬 한 줄, 3열, 로고와 이름·해지 난이도·가격 배치를 확인했다. 로컬에 등록된 3개 서비스의 로고가 표시된다.
- 계산기: 초기 검색 결과 숨김, 선택 목록, 월 환산 합계·예산 카드, 월·연·일 결과를 확인했다. 예시 요금제 3개와 예산 40,000원에서 월 32,650원, 연 391,800원, 하루 1,073원, 예산 7,350원 남음으로 표시됐다.
- 내 구독: 왼쪽 요약 및 예산과 오른쪽 검색 및 구독 목록, 한 번에 하나가 열리는 서비스별 추천을 확인했다. 로컬 샘플에는 연결된 다른 공식 요금제 데이터가 없어, 실제 대체 요금제 추천이나 AI 응답은 이 대조에 포함하지 않았다.
- 확인 명령: Gradle `compileJava processResources --offline --console=plain` 및 변경된 리소스 재처리. 브라우저에서 확인한 세 화면에서 페이지 스크립트 오류는 없었다.
