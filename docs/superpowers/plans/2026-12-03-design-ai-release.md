# Design, AI, and Release Plan

> **For agentic workers:** Follow `superpowers:executing-plans` and `superpowers:test-driven-development` task by task. Update the project handoff after each verified phase.

**Goal:** Finish the agreed desktop web experience, make launch features and AI behavior explicit and trustworthy, verify the complete product, then deploy and debug the production release.

**Architecture:** Keep the current Spring Boot and Thymeleaf application. Refine its existing page templates and CSS against the approved desktop design, retain deterministic price calculations and account-owned subscription data, and use AI only as an opt-in explanation layer over verified catalog facts. Validate locally before publishing to the existing Docker/Railway production path.

**Tech Stack:** Java 21, Spring Boot, Thymeleaf, Spring Data JPA, H2 tests, MySQL production, Playwright, Docker, Railway.

**Spec:** `docs/superpowers/specs/2026-11-30-full-frontend-redesign-design.md`; current review: `.design/confirmed-web-implementation/DESIGN_REVIEW.md`.

## Global Constraints

- Preserve the agreed desktop layout unless the user selects a new direction: category rail, unified service/merchant search, sort tags, three service cards per row, and separate cancellation/refund guide tabs.
- Keep the service-finding, anonymous cost calculator, and account-backed subscription manager as distinct products flows.
- Never invent service prices, cancellation instructions, logos, or benefits; show an explicit unverified state when evidence is missing.
- Do not imply automatic access to card transactions or phone app usage.
- Send email only with global and per-subscription consent; no test run may send real mail.
- Call external AI only after separate user consent and an explicit request; do not send direct identifiers, transaction records, payment dates, or payment route.
- For subscription comparisons, calculate all totals in deterministic application code; AI may explain the verified inputs but must not invent prices, benefits, or usage.
- Keep desktop as the current visual scope. Mobile is deferred by the user's prior direction.
- Do not issue, branch, commit, push, open a PR, merge, or deploy before completing review and required authorization gates in `AGENTS.md` and the current session.

## Review Focus

- Unverified prices, logos, merchant names, or guide screenshots must not look confirmed — catalog and detail rendering checks.
- Scheduled reminders must respect date, global consent, per-subscription channel toggles, and delivery idempotency — scheduler integration tests.
- AI calls must require consent and explicit user action, be owner-scoped, and only receive the minimum verified comparison context — service/controller tests.
- AI output must not overrule exact arithmetic or claim unavailable benefits — parser/client tests with fixed inputs.
- Deployment must not start with missing or invalid required environment variables, OAuth callbacks, or persistent database settings — production configuration review and post-deploy smoke checks.

## Completed prerequisite

### Task 1: Verify scheduled reminders

- [x] Add and run `SubscriptionReminderSchedulerTest` for reminder timing, no early delivery, in-app deduplication, consented email delivery, disabled per-subscription email, and email deduplication.
- [x] Keep SMTP mocked in tests; the user separately confirmed receipt of a real, one-off settings test email.
- [x] Record outcomes in `docs/superpowers/handoff-2026-11-25.md`.

## Applied product choices

- Preserve the approved desktop layout.
- Keep the fake-data demo only as a local preview; it is disabled by default and returns 404 outside the local-test profile.
- Retain AI plan advice as explicit opt-in, user-triggered reference text, with an explicit usage-evidence limitation.

## Task 2: Complete desktop design pass

**Files:** `src/main/resources/templates/services.html`, `guide.html`, `my-subscriptions.html`, `calculator.html`, associated `static/css/*.css`; `.design/confirmed-web-implementation/DESIGN_REVIEW.md`.

- [x] Capture the catalog and guide pages in Playwright; verify guide step numbers, text, and large example screens stack vertically at desktop width.
- [ ] Refine catalog cards and empty states for missing official logo, verified price, and difficulty data. Keep service name, logo/fallback, difficulty, and price state immediately scannable.
- [x] Label generic guide diagrams as illustrative examples that may differ from the actual service UI; never present generated mock screens as exact service UI.
- [ ] Keep caution, post-cancellation effects, feedback, and correction/report actions in their agreed vertical sections.
- [ ] Check keyboard focus, contrast, heading order, console errors, and the approved 3-column desktop grid.
- [ ] Save updated captures and review notes in `.design/confirmed-web-implementation/`.

## Task 3: Feature inventory and launch scope

**Files:** relevant public navigation/templates, `feature-demo.html`, `static/demo/`, `docs/PROJECT-GUIDE.ko.md`, FAQ and launch notes.

- [x] Inventory launch, local preview, and deferred capabilities in `docs/LAUNCH-SCOPE.ko.md`.
- [x] Keep service search and cancellation/refund guidance, cost calculator, account-backed subscription tracking, email reminder settings, and public inquiry/report flows.
- [x] Hide the fake demo from public home/login and disable its route by default; enable it only in the local-test profile.
- [x] Clearly defer native device usage collection, banking/transaction imports, Kakao business-message delivery, and automatic URL-to-subscription detection until their provider and permission prerequisites exist.
- [x] Update guide diagrams and FAQ limitations; document launch, local preview, deferred, and external setup items in `docs/LAUNCH-SCOPE.ko.md`.

## Task 4: Make AI comparison evidence-led

**Files:** `ai/PlanAdviceClient.java`, `service/PlanAdviceContextService.java`, `service/PlanRecommendationService.java`, subscription template, AI tests and `docs/AI-PLAN-ADVICE.ko.md`.

- [x] Add tests proving no client call occurs without consent or with missing verified facts; verify the signed-in owner and selected subscription are passed to the account-scoped context builder.
- [x] Keep deterministic monthly and per-use arithmetic in Java. Pass only the existing minimum verified fields to the AI provider.
- [x] Shape the response around explicit evidence: current plan, candidate plan, Java-computed monthly price difference, registered benefits, usage frequency limitation, and a reason to keep the current plan when no switch is supported. Per-use price was removed from the AI context and response.
- [x] Ensure missing/old evidence produces a clear “not enough verified information” response and never an invented recommendation.
- [x] Keep one service selected at a time; avoid analyzing every saved service automatically.
- [x] Verify the consent gate at the service boundary and update privacy and AI documentation.

## Task 5: Full verification and debugging

- [x] Run reminder, demo-route, and AI boundary tests; the final full Gradle suite passed with 179 tests.
- [x] Run the final full Gradle suite and `git diff --check` after the demo, AI context, and UI changes.
- [x] Run the app locally and use Playwright on service catalog, service guide, calculator, contact, login, about, FAQ, and local demo routes. OAuth-only saved subscription flows still require an authenticated browser session for visual smoke testing.
- [x] Confirm no browser console errors on the guide page and verify the default demo block in the automated suite. No external SMTP or AI call was made during tests.
- [x] Record authentication and catalog data gaps as explicit deployment limits; do not claim them verified.

## Task 6: Deploy and production smoke test

- [x] Review local Railway CLI/link state and production configuration. Railway CLI/project link is absent; Docker is installed. Never print secret values.
- [ ] Confirm required production variables and durable database in the Railway project before deployment. Do not deploy a configuration that silently falls back to in-memory H2.
- [ ] Deploy only the reviewed, tested source using the previously authorized deployment path. This remains unavailable until a Railway project, durable database, and runtime configuration are connected and checked.
- [ ] Smoke-test public catalog/search/detail, login callback, account isolation, subscription add/edit/delete, alert settings, and scheduler behavior without sending an unsolicited real email.
- [ ] Fix production-only issues, re-run relevant tests, and update handoff with deployment URL, timestamp, revision, verified flows, and remaining limits.

## Completion criteria

All approved desktop changes are visible in the local browser; feature and AI policies are reflected in UI and documentation; the scheduler and full test suite pass; production deployment succeeds; critical post-deployment flows are smoke-tested; and the handoff clearly records verified behavior and any unverified integrations.
