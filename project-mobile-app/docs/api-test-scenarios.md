# Android Learner API — Test Scenarios

**Version:** 1.0  
**Owner:** Mobile/API tester  
**Date:** 2026-12-06  
**Status:** Ready to run with a dedicated test account

## 1. Objective and pass criteria

Verify that the Android learner client and live backend agree on request paths, authentication, payload fields, response data, error handling, and the main learner journeys. A case passes when the observed HTTP result and Android behavior match the expected result below and no data belonging to another learner is returned.

These scenarios are instructions for a tester. They have not been run by the assistant.

## 2. Scope

Included: learner routes currently declared by Android and present in the live OpenAPI at `https://doangay.duckdns.org/v3/api-docs`, including auth, profile, catalog, learning attempts, writing feedback, progress/ranking, review, and reminder APIs.

Excluded: admin routes, phone verification, Google linking, and provider/deployment administration. The Android app currently has no FCM token provider; reminder-device tests therefore require a real token from a test device or can be marked blocked. Stage progress is a backend legacy API and is tested separately from attempt progress.

Contact-change verification: the old Retrofit `POST /me/contact-changes/{changeId}/verify` is absent from live OpenAPI. The current backend completes Gmail changes through Google OAuth with `change_id`. See [User API §6.4](user-api-contract.md#64-gmail-verification-and-change).

## 3. Preconditions and safe test data

1. Prefer staging. If testing the live host, use only accounts and lesson data created specifically for testing.
2. Prepare learner A and learner B, a test mailbox that can receive OTP, and one published lesson with vocabulary items, listening questions, writing prompts, and playable WAV audio.
3. Save IDs returned by the API: `USER_A`, `USER_B`, `ATTEMPT_ID`, `QUESTION_ID`, `PROMPT_ID`, `ITEM_ID`, `AUDIO_ASSET_ID`, `REVIEW_ATTEMPT_ID`, `SOURCE_ATTEMPT_ID`, and any challenge/session IDs.
4. Do not paste real passwords, bearer tokens, refresh tokens, OTPs, or push tokens into this document or shell history. Keep them in local environment variables and clear them after testing.
5. A few cases deliberately revoke sessions or change passwords. Run them only with disposable test accounts; do not reuse the account that owns important data.

## 4. Curl setup

The Android app uses HTTPS. Set the base URL to the same value:

```bash
export BASE_URL='https://doangay.duckdns.org/api/v1'
export ACCESS_A='<access-token-for-test-learner-A>'
export REFRESH_A='<refresh-token-for-test-learner-A>'
```

Authenticated request pattern:

```bash
curl -i "$BASE_URL/me" \
  -H "Authorization: Bearer $ACCESS_A"
```

JSON mutation pattern:

```bash
curl -i -X PUT "$BASE_URL/me/review-reminders" \
  -H "Authorization: Bearer $ACCESS_A" \
  -H 'Content-Type: application/json' \
  -d '{"enabled":true}'
```

Capture status, response body, and `x-request-id` where present. The live OpenAPI currently reports `200` broadly, while some controller methods may return `201`, `202`, or `204`; record the actual status and compare it with the controller/Android `Call<T>` expectation. A `204` response should have no response body.

## 5. Test cases

### A. Public catalog and authentication

| ID | Endpoint(s) | Steps | Expected result |
|---|---|---|---|
| TC-AUTH-01 | `GET /topics`, `GET /bands` | Call each without a bearer token. | `2xx`; JSON contains `topics`/`bands`, stable IDs, labels, and ascending `sort_order`. Android onboarding/profile renders server values rather than a stale hard-coded list. |
| TC-AUTH-02 | `GET /lessons`, `GET /me/catalog`, `GET /me`, `GET /me/preferences`, `GET /me/reviews`, `GET /me/progress`, `GET /auth/session` | Call each without Authorization. | `401`; no learner data is returned. Live curl previously confirmed these routes reject requests without a token. |
| TC-AUTH-03 | `POST /users`, `POST /auth/login` | Register a unique test username, then log in with the same username/password and `device_label`, `platform:"android"`. | Registration creates a learner. Login returns non-empty access/refresh tokens, a session, and user. Android stores the refresh token and enters the correct onboarding/Home path. |
| TC-AUTH-04 | `POST /users`, `POST /auth/login` | Try duplicate username; then login with a wrong password and an unknown username. | Duplicate is rejected with a validation/conflict error. Invalid login failures use the same public error presentation and do not reveal whether the username exists. |
| TC-AUTH-05 | `POST /auth/refresh` | Refresh with `REFRESH_A`; save returned tokens; call again with the new refresh token. | Each successful refresh returns a usable new token pair for the same session. Android persists the replacement refresh token before continuing. |
| TC-AUTH-06 | `POST /auth/refresh`, protected `GET /me` | On a disposable account, reuse an already rotated refresh token; then try the old access token. | Old refresh token is rejected according to backend reuse policy; revoked session cannot be restored. Android clears local tokens and shows an auth/security state, not a network error. This case may invalidate the test account's session family. |
| TC-AUTH-07 | `GET /auth/session`, `GET /me/sessions` | With a valid token, read current session and session list. | Current session is marked current and appears in the list; session belongs to the authenticated learner. |
| TC-AUTH-08 | `POST /auth/logout`, `GET /me` | Logout, then call a protected endpoint using the old access token and try its refresh token. | Logout reports success; old session/tokens cannot access protected data. Android clears local session only after backend logout succeeds. |
| TC-AUTH-09 | `POST /auth/activity` | Send an authenticated activity request, then inspect session activity timestamp if available. Repeat immediately. | First request succeeds. Activity does not create a new session or reveal account data; Android throttles repeated signals to at most one per minute. |
| TC-AUTH-10 | Password-reset challenge start/resend/verify/complete | Start recovery for the test mailbox, wait until the allowed resend interval, resend, enter an invalid OTP, then the real OTP, and complete with a new password. | Start response stays generic before verification. Invalid OTP is rejected; valid OTP yields a one-time reset grant; completion changes password and revokes all sessions. Old password fails, new password works. Requires email provider/test inbox. |

### B. Profile, preferences, verification, and sessions

| ID | Endpoint(s) | Steps | Expected result |
|---|---|---|---|
| TC-PRO-01 | `GET /me`, `PATCH /me` | Read profile; patch `{"display_name":"QA Learner"}`; read again. Try sending a contact/verification field through PATCH. | Own profile is returned and permitted display name persists. Unsupported contact fields are rejected; other users' contact data is never exposed. |
| TC-PRO-02 | `GET /me/preferences`, `PUT /me/preferences` | Read preferences; save a valid `band` and at least one returned `topic_id`; read again. Then submit an unknown topic/band. | Valid selection persists using backend IDs. Invalid IDs produce a validation error and do not partially replace valid preferences. |
| TC-PRO-03 | Email verification start/resend/verify | Start verification for the saved test email; resend after the response's allowed time; try a wrong code; then submit the received code. | Challenge is returned without exposing the OTP; wrong code is rejected; correct `code` verifies the email and subsequent `GET /me` reflects verified status. Requires provider configuration. |
| TC-PRO-04 | `POST /me/contact-changes` and proposed `POST /me/contact-changes/{changeId}/resend`, `POST /me/contact-changes/{changeId}/verify` | Once the selected OTP flow is implemented, start a Gmail change, resend, try the old code and a code from another purpose, then submit the new code. Also test expiry and an already claimed Gmail. | Only the latest valid change code completes the pending request. The old Gmail remains current before success. The new Gmail becomes current once, and existing sessions are revoked. Pending implementation. |
| TC-PRO-05 | `GET /me/sessions`, `DELETE /me/sessions/{sessionId}` | Login the same test learner in two sessions. From session A revoke session B; use B, then use A. Also try an unknown session ID. | B is rejected, A remains valid, and unknown/unowned IDs do not disclose ownership. If revoking the current session, Android clears local tokens after success. |
| TC-PRO-06 | `POST /me/sessions/revoke-all` | From a disposable learner, revoke all sessions and then try each access/refresh token. | All sessions are invalidated, including current; tokens cannot restore them. Android returns to login after backend success. |
| TC-PRO-07 | `POST /me/password-change` | On a disposable learner, use wrong current password, then correct current password plus a new valid password. | Wrong current password is rejected without changing sessions. Successful change revokes every session; login succeeds only with the new password. |

### C. Lesson catalog and audio

| ID | Endpoint(s) | Steps | Expected result |
|---|---|---|---|
| TC-CAT-01 | `GET /lessons`, `GET /me/catalog` | With bearer token, request without filters, then with a valid `band` and `topic`. | `2xx`; published lessons only, IDs and band/topic fields are populated, filters work, and catalog reflects the learner's selected preferences. Without token, live backend returns `401`. |
| TC-CAT-02 | `GET /lessons/{contentId}` | Fetch a published lesson, then an unknown/unpublished ID. | Published response contains learner-safe content. Unknown/unpublished lesson is not returned as learner content (normally `404`). Before listening submission, answer keys/transcript/explanations are absent. |
| TC-CAT-03 | `GET /lessons/{contentId}/audio`, `GET /lessons/{contentId}/audio-assets/{assetId}` | Download both known audio forms using the test lesson; save to temporary files. Try an unknown asset ID. | Valid files return WAV content (`audio/wav`, RIFF header) and can be played by Android. Unknown content/asset is not served. `lessonAudioAsset` uses a distinct cache key per content/asset. |

### D. Lesson attempts and submissions

| ID | Endpoint(s) | Steps | Expected result |
|---|---|---|---|
| TC-LES-01 | `POST /me/lessons/{contentId}/attempts`, `GET /me/lessons/{contentId}/attempts/{attemptId}` | Start an attempt, record `attempt_id`, start again for the same learner/lesson, then read the attempt. | Second start resumes the single open attempt. Response includes `current_step`, status, progress, saved drafts, and a snapshot. Before listening submission, answer keys and transcript are not exposed. |
| TC-LES-02 | `PUT .../vocabulary/{itemId}` | Mark each vocabulary item `{"seen":true}`; read attempt. Then mark one `seen:false`. | Progress counters/state update and persist. Attempt owner only can read/change it. App indicates saved only after server acknowledgment. |
| TC-LES-03 | `PUT .../listening/drafts/{questionId}` | Save an answer, reload the attempt, then overwrite it with another answer. | Draft is returned on reload and latest value is retained. Blank/invalid payload returns the standard validation envelope. |
| TC-LES-04 | `POST .../listening/audio-completions` | First call before vocabulary is complete; then mark all vocabulary, play full audio and submit actual `audio_asset_id` and `played_ms`. | Premature completion is rejected. Full completion is accepted once and persisted; replay/seek-only behavior follows backend audio validation. |
| TC-LES-05 | `POST .../listening/submissions` | With vocabulary complete and without calling audio-completions, try missing/blank answers, then submit complete answers with UUID `idempotency_key`. Repeat same key/body, then same key with a changed answer; submit again with a new key. | Incomplete answers are rejected. Complete answers submit successfully even when audio was not played to the end; that attempt remains `audio_completed=false`. Valid submission returns score/results/transcript. Same key/body replays same result; changed body with same key returns `409 IDEMPOTENCY_KEY_REUSED`; a new key creates a practice submission without changing first-attempt metrics. Wrong answers are still accepted. |
| TC-LES-06 | `PUT .../writing/drafts/{promptId}` | Save valid and short draft sentences; reload attempt. | Draft persists. Dictionary warning may appear but does not block saving. |
| TC-LES-07 | `POST .../writing/submissions` | Try omitted prompt, too-short sentence, and duplicate normalized sentences; then submit valid answers for every prompt with UUID idempotency key and timezone fields. | Invalid submissions return validation errors. Valid submission completes once, returns per-prompt result, feedback state, points/cap data, and dictionary warning. Missing target vocabulary can be reported but does not block otherwise valid writing. |
| TC-LES-08 | `POST .../writing/submissions`, `GET /me/learning/history`, `GET /me/learning/attempts/{attemptId}/writing-feedback` | Try submitting writing again; read paged history and feedback job. | Second writing submission is rejected with `SUBMISSION_ALREADY_COMPLETED`; history includes attempt and first/best listening data; feedback job exists even when provider is unavailable. |
| TC-LES-09 | `POST .../writing-feedback/{jobId}/retry`, `POST .../writing-feedback/corrections` | After feedback is available, retry a failed job; submit one correction for a prompt, then try a duplicate/excess correction. | Retry is idempotent and creates/returns the appropriate generation. Correction retains original answer and enforces allowed correction count. Provider/quota dependent. |

### E. Stage progress, progress summary, names, and ranking

| ID | Endpoint(s) | Steps | Expected result |
|---|---|---|---|
| TC-PRG-01 | `GET /me/lessons/{contentId}/progress`, `PUT /me/lessons/{contentId}/progress/{stageId}` | Read initial stages; set `stage_1` and `stage_2` to true, read again, then set one false. Try an unknown stage. | Response contains `content_id` and both booleans; valid update persists; unknown stage returns validation error. These flags are legacy and must not be treated as the source of attempt completion. |
| TC-PRG-02 | `GET /me/progress` | Read before and after completing a lesson/review. | Summary counters, points, cap use, streak, and latest active date are internally consistent and scoped to the learner. |
| TC-PRG-03 | `GET /me/ranking` | Request `period=week`, `month`, `all_time`; test pages and invalid period/page/size. | Valid periods return paged ranking, stable public profile IDs, tied ranks as equal, and first-listening accuracy separately. Invalid parameters return validation errors. |
| TC-PRG-04 | `GET /me/public-name`, `PUT /me/public-name` | Read default alias; set a valid name; clear it; try short, long, markup, email/phone-like, or blocked values. | Valid name persists or returns to alias. Invalid/private names are rejected. Cooldown behavior and hidden-name rules follow backend contract; use disposable account if testing rename limits. |
| TC-PRG-05 | `POST /me/public-name/reports` | Report a test public profile with each allowed reason; repeat an open report for same target. | Report accepted once; duplicate open report is rejected/returns existing conflict without exposing account identity. |

### F. Review and reminders

| ID | Endpoint(s) | Steps | Expected result |
|---|---|---|---|
| TC-REV-01 | `GET /me/reviews`, `POST /me/reviews/{sourceAttemptId}` | Complete a lesson; read milestones; start review from a completed source attempt; start again. | D+1/D+3/D+7 milestones appear with status; start resumes the same active review attempt. Invalid/non-owned source attempt is not disclosed. |
| TC-REV-02 | `GET /me/reviews/attempts/{reviewAttemptId}`, `GET .../audio` | Read own review snapshot/audio; try another learner's review ID. | Snapshot uses original lesson version and includes saved drafts; WAV is available for owner. Non-owner cannot read/audio the review. |
| TC-REV-03 | `PUT /me/reviews/attempts/{id}/drafts/{kind}/{itemId}` | Save vocabulary, listening, and writing drafts; read attempt again. | Each valid `answer` persists under the correct kind/item. Invalid kind/item is rejected without changing other drafts. |
| TC-REV-04 | `POST /me/reviews/attempts/{id}/submissions` | Submit incomplete payload, then complete payload with UUID key; repeat same key/body and changed body/key. | Required vocabulary/listening/audio/writing fields validated. Successful due-date attempt completes milestone and awards once; replay is idempotent; changed body with same key is rejected. Outside due date remains history without milestone points. |
| TC-REV-05 | `GET /me/review-history` | Read default and later pages; test negative page, size 0, and size >100. | Own paged sessions only; invalid pagination is rejected. |
| TC-REV-06 | `GET/PUT /me/review-reminders` | Read preference, set enabled true, read again, set false. | Response `enabled` matches stored choice. In-app milestones remain available whether push is on or off. |
| TC-REV-07 | `PUT /me/review-reminders/devices`, `DELETE /me/review-reminders/devices/{deviceKey}` | Register/update a real FCM test token, register same device key with rotated token, delete it, then delete again. | First/update returns `registered:true`; deletion returns `removed:true`; other learners' devices remain untouched. No push delivery claim unless provider is configured. Block if no real test token. |
| TC-REV-08 | `GET /me/review-reminders`, device endpoints | Repeat requests with learner B token using A's device key. | A's device/token is not exposed or removed by B. |

### G. Cross-account and Android smoke tests

| ID | Surface | Steps | Expected result |
|---|---|---|---|
| TC-SEC-01 | All authenticated resource families | Create/read resources as A; try each relevant ID with B token (sessions, attempts, reviews, audio, and device key). | No cross-account data or mutation; endpoint returns its documented generic not-found/forbidden response. No response reveals the resource owner. |
| TC-SEC-02 | Error handling | Send malformed JSON, missing required fields, invalid UUID/path IDs, and expired/revoked access token. | JSON errors use `{error:{code,message,...}}` when documented; no stack trace, password, token, OTP, or other learner data is returned. Network/5xx does not cause Android to claim logout. |
| TC-APP-01 | Android app | Register/login, restore session, load topics/bands/catalog, open lesson, play audio, complete vocabulary/listening/writing, open history/progress/ranking, open review settings, logout. | UI calls the matching API, shows backend state only after acknowledgment, preserves drafts after navigation/restart, and handles unauthorized/network errors distinctly. Record device/API build and test account IDs (not secrets). |
| TC-APP-02 | Android app | Verify API methods currently available only at repository level: stage progress and reminder-device register/remove. | Methods build and serialize the documented paths/payloads. No screen-level success is expected yet: stage progress is legacy; reminder devices need the not-yet-configured FCM provider. |

## 6. Endpoint coverage index

Use this index to ensure every in-scope OpenAPI operation is exercised at least once:

| API family | Operations | Test cases |
|---|---|---|
| Auth and account lifecycle | register, login, refresh, session, logout, activity, password reset start/resend/verify/complete | TC-AUTH-03–10 |
| Public catalog and lesson content | topics, bands, lessons, catalog, lesson detail, lesson audio, asset audio | TC-AUTH-01–02, TC-CAT-01–03 |
| Profile and learner settings | profile read/update, preferences read/update, email OTP start/resend/verify, contact change start/verify, password change, session list/revoke/revoke-all | TC-PRO-01–07 |
| Learning attempts | attempt start/read, vocabulary, listening draft/audio completion/submission, writing draft/submission, history | TC-LES-01–08 |
| Writing feedback | read, retry, correction | TC-LES-08–09 |
| Progress/ranking/public name | stage progress read/update, summary, ranking, public-name read/update/report | TC-PRG-01–05 |
| Review/reminders | milestones, start, attempt read/audio, drafts, submissions, history, preference read/update, device register/delete | TC-REV-01–08 |

## 7. Execution record

Copy this table for a run. Record actual HTTP status and a redacted request ID; never paste credentials, OTPs, or push tokens.

| Test ID | Date/build/backend | Actual status/result | Pass/Fail/Blocked | Defect/reference |
|---|---|---|---|---|
| TC-___ |  |  |  |  |

### Known constraints before running

- Live Swagger's generated `servers.url` currently says HTTP; use the app's HTTPS base URL for cURL.
- Swagger lists `POST /users` success as `200`, while backend source may return `201`; several OTP/contact/session operations may also use `202`/`204`. Record actual status and reconcile the OpenAPI response declarations.
- The selected contact-change OTP flow is pending implementation. Live OpenAPI has the change-start route, while the planned resend and verify routes are still absent.
- Runtime success for authenticated routes requires a test bearer token. A `401` without a token confirms access control only; it does not prove successful response/model compatibility.
- Writing feedback, email OTP, and push delivery depend on provider configuration. A provider-unavailable result should be reported separately from request/contract failures.
