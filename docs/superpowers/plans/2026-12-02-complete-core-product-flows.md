# Complete remaining core product flows

## Scope

Finish the user-facing flows that the approved product spec requires and that are still disconnected in the current code. Preserve the approved screen design. Do not send external email, Kakao messages, or AI requests during this work. Do not add or run tests unless the user asks.

## Tasks

1. [x] **Keep calculator selections through sign-in and save them as subscriptions.** The calculator creates an authenticated continuation URL for selected verified KRW plans, passes monthly-use counts, and Spring Security restores the URL after login. New OAuth accounts carry the safe `/my/**` target through onboarding. The import page asks for a next billing date, payment route, alert choices, and explicit confirmation that each item is already an active subscription. It saves one selected item at a time and carries the remaining items forward.
2. [x] **Complete persisted usage records.** Added owner-scoped monthly usage entries (one entry per subscription and month), manual entry/history UI, updates to the latest count used for per-use cost and AI plan comparison, and cleanup when a subscription is deleted. The web app does not claim to read device usage.
3. [x] **Verify implementation readiness and document external dependencies.** `processResources compileJava --offline --console=plain` succeeded. Local browser flow: public contact form → completion page, `/admin` dashboard and `/admin/contacts` after local admin sign-in, calculator page, and unauthenticated calculator-import route → `/login`. External OAuth and authenticated subscription persistence still require provider credentials and a real verified plan catalog.

## Remaining live-integration requirements

- Google/Kakao OAuth credentials are not configured, so signed-in pages and OAuth return-through-onboarding cannot be exercised against a provider yet.
- The user deferred Gmail SMTP setup and real mail sending until account setup; do not set credentials or send email before that configuration.
- Kakao scheduled billing notices need an AlimTalk business-message sender, approved templates, and provider credentials. The Kakao Developers FAQ distinguishes one-way service notices (AlimTalk) from the Kakao message API, which is for user-to-user messages: https://developers.kakao.com/docs/ko/kakaotalk-message/faq
- Automatic phone usage is outside this web app's permissions. Android requires native usage access through `UsageStatsManager`: https://developer.android.com/reference/android/app/usage/UsageStatsManager. Apple requires the native Family Controls entitlement and the person's authorization for app/site usage data: https://developer.apple.com/documentation/FamilyControls/requesting-the-family-controls-entitlement and https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.family-controls.app-and-website-usage
- No verified catalog plans are currently seeded in local H2. Preview prices are labeled as examples and intentionally cannot be saved as a user's real subscription.

## Constraints

- Java 21, Spring Boot, Thymeleaf, existing OAuth account ownership checks.
- Do not imply that the web app reads phone usage or payment history automatically.
- User consent is required before data is sent to external AI or notification providers.
- Existing UI design is frozen for this pass; add only controls needed to complete these flows.
- No commits, pushes, PRs, or deployments without the user's approval.
