# Local test account implementation plan

1. [x] Add an isolated `local-test` profile with local-only binding and an enabled login control.
2. [x] Create a fixed local identity, store a Spring Security session, and seed fictional subscriptions once.
3. [x] Compile and manually verify login, protected account/dashboard pages, seeded examples, and logout. Record that actual Google/Kakao OAuth still needs provider credentials.

Verification: `processResources compileJava --offline --console=plain` succeeded. Playwright local sign-in reached `/my/subscriptions` with two fictional records and a 16,750원 monthly equivalent, `/my/account` rendered the account, and the UI remained on localhost:8084. The app runs with the `local-test` profile bound to loopback. OAuth sign-in is still unavailable until client credentials are configured.

Constraints: preserve production OAuth-only behavior, keep the test identity visibly fictional, do not call external services, and do not add/run automated tests unless the user asks.
