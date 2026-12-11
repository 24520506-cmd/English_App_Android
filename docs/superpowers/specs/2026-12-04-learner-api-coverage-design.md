# Learner API Coverage Design

**Date:** 2026-12-04  
**Status:** Awaiting user review  
**Scope:** Android learner app integration with the current backend source

## Goal

Complete Android learner coverage for the backend routes that are in scope, with particular focus on the two route groups missing from the current Retrofit layer: lesson stage progress and review reminder device registration. Keep the backend unchanged and leave the final test run to the user.

## Scope

Included:

- `GET /me/lessons/{content_id}/progress`
- `PUT /me/lessons/{content_id}/progress/{stage_id}`
- `PUT /me/review-reminders/devices`
- `DELETE /me/review-reminders/devices/{device_key}`
- The existing `GET/PUT /me/review-reminders` preference routes, connected to the relevant learner setting if the current UI has an appropriate entry point.
- A route coverage audit of learner endpoints declared by the backend controllers versus Android Retrofit, repository, and UI call sites.

Excluded:

- Phone OTP and Google linking, per user direction.
- Admin routes and backend changes.
- Running tests; provide the user with the focused test/build commands after implementation.

## Design

Add typed request/response models and Retrofit declarations that match the backend controller shapes. Add repository methods using the app's existing authenticated request and result patterns. Integrate stage progress with the lesson flow without replacing attempt APIs, since the backend contract identifies stage progress as a legacy compatibility route. Integrate reminder device registration/removal with the existing review reminder setting, using an available push token/device key only; do not invent or hard-code credentials. If the app has no configured push-token provider, expose the API integration cleanly and document that runtime push registration depends on providing one.

Preserve server responses as the source of truth: update visible progress or reminder state only after a successful response, and surface failures through existing UI error patterns. Do not retry mutations automatically unless the existing repository already does so safely.

## Coverage audit output

Update the existing API comparison documentation with endpoint-level statuses:

- backend route exists;
- Android API declaration exists;
- repository method exists;
- learner UI invokes it;
- runtime verification status.

Mark runtime verification as not run in this task. Distinguish out-of-scope admin, phone OTP, and Google routes from accidental gaps.

## Validation

Add focused test coverage for request paths, payload field names, response handling, and repository/UI behavior using the project's existing test setup. Do not run the tests or build in this task; provide exact commands for the user to run. Avoid claiming runtime success until those commands and a device/backend smoke test have been completed.

## Acceptance criteria

1. Both lesson stage progress routes are declared and called from the learner lesson flow using backend field names `content_id`, `stages`, `stage_id`, and `completed`.
2. Reminder device registration and removal match the backend's `device_key` and `push_token` contract and are connected where the app has the required token source.
3. Reminder preference reads/writes remain consistent with backend `enabled` response/request fields.
4. The API comparison document identifies every backend learner route as wired, intentionally excluded, or still missing, without labeling source inspection as runtime success.
5. Tests are added and their run commands are reported; they are not executed by the assistant.
