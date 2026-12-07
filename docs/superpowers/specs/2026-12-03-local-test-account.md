# Local test account

## Intent

Let the project owner use authenticated subscription pages locally without creating Google or Kakao OAuth applications first. The ordinary production sign-in remains Google/Kakao only.

## Chosen approach

Add a one-click local test account on the login page, enabled only with the `local-test` Spring profile. This is the shortest way to explore the real protected screens without adding a password-login feature or weakening production security. The local server binds to `127.0.0.1`. The test account is clearly named and receives a small set of fictional sample subscriptions so the dashboard, alert switches, usage records, and plan comparison have data to display.

## Requirements

- No test-account controller or button is active without `local-test` profile.
- Use a fixed provider/subject pair (`local-test` / `preview-user`) and authenticate through Spring Security's session repository.
- Seed the account once with email reminders disabled and fictional services whose names clearly identify them as samples.
- The user can edit/delete sample entries and add their own entries during the local session.
- Keep OAuth providers and their account identity logic unchanged.
- No external email, Kakao, or AI request is triggered by creating the local account.

## Verification

Compile, run with the local-only profile on the local interface, sign in from `/login`, and manually inspect `/my/subscriptions`, `/my/account`, and logout. Do not add or run a test suite unless requested.
