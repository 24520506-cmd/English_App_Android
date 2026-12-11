# User REST API contract

**Updated:** 2026-12-09. **Owner:** Product/Engineering.

**Scope:** Learner Android and backend. Admin uses a separate web app. Phone OTP is out of scope.

## 1. Purpose and authority

See the [product specification](product-spec.md) and [QA checklist](learner-api-checklist-2026-12-07.md) for tested behavior and remaining gaps. Gmail OTP verification and password recovery have been exercised on Android. Google linking and completing a contact change have yet to pass live end-to-end.

## 2. Common HTTP conventions

| ID | Rule | Priority | Source |
|---|---|---|---|
| API-01 | Base path is `/api/v1`. Production base URL is `https://doangay.duckdns.org/api/v1/`. Production traffic uses HTTPS and JSON UTF-8, except the Google redirect callback. | Must | Backend owner, 2026-11-07 |
| API-02 | Authenticated calls use `Authorization: Bearer <access_token>`. The server derives `user_id`, role, and session from the validated token and live session record, never a client supplied owner ID. | Must | `SES-03`–`SES-04`, `USR-08` |
| API-03 | `access_token` expires 15 minutes after issue. Refresh rotates its token on every successful call; session idle and absolute limits are those in `SES-08`. Tokens are opaque to UI code. | Must | `SES-08`–`SES-15` |
| API-04 | All timestamps are ISO 8601 UTC strings such as `2026-10-25T12:00:00Z`. IDs are opaque strings; clients do not infer account or session details from them. | Must | Proposed interface |
| API-05 | Success responses contain the resource directly. Errors use the envelope in §4, with a stable `code` for app behavior and a Vietnamese `message` for display. Passwords, OTPs, and tokens never appear in logs or error responses; tokens appear only in the intended success response. | Must | `AUTH-02`–`AUTH-04`, `VER-04`, `REC-03` |
| API-06 | Mutating requests that can be retried after a lost response accept `Idempotency-Key` (UUID string). A repeated key with the same authenticated user, endpoint, and body returns the original result; a changed body returns `409 IDEMPOTENCY_KEY_REUSED`. The server retains keys for at least 24 hours. | Must | Proposed control for `SES-12`, `REC-05` |
| API-07 | For an endpoint with an active session, `401 SESSION_EXPIRED`, `SESSION_REVOKED`, or `SESSION_INVALID` means reauthentication; `401 REFRESH_REUSE_DETECTED` means a separate security message. Network/5xx errors do not prove that the session ended. | Must | `SES-11`–`SES-16` |

The `Idempotency-Key` retention period is an interface proposal, not a business rule already approved. A refresh request is **not** generically retried: after an uncertain refresh result, replaying the old token risks the reuse response under `SES-11`.

## 3. Shared representations

### 3.1 Account and session

```json
{
  "user_id": "usr_7f82",
  "username": "minh_learner",
  "role": "learner",
  "status": "active",
  "profile": { "display_name": "Minh" },
  "contacts": {
    "email": { "masked_value": "m***@gmail.com", "verified_at": null },
    "pending_change": null
  }
}
```

`user_id` is stable across sessions and contact changes. `role` is `learner` or `admin`; registration can create only `learner`. `contacts.email` is `null` if never saved; otherwise it exposes a masked value and a nullable verification timestamp. A pending contact is shown separately and never replaces the current contact until confirmed. Ranking displays the registration username, with an alias when hidden by an admin. Profile display name is separate.

```json
{
  "session_id": "ses_d04b",
  "device_label": "Samsung A54",
  "platform": "android",
  "created_at": "2026-10-25T12:00:00Z",
  "last_activity_at": "2026-10-25T12:00:00Z",
  "idle_expires_at": "2026-11-01T12:00:00Z",
  "absolute_expires_at": "2026-11-24T12:00:00Z",
  "is_current": true
}
```

Only live sessions appear in the session list. A device label is descriptive, not proof of device identity. `last_activity_at` advances only for authenticated active interactions defined in `SES-09`–`SES-10`; refresh, polling, push, and merely opening the app do not advance it. Admin idle/absolute limits are 30 minutes/8 hours; learner limits are 7 days/30 days.

### 3.2 Token response

```json
{
  "access_token": "opaque-access-token",
  "access_expires_at": "2026-10-25T12:15:00Z",
  "refresh_token": "opaque-refresh-token",
  "session": { "session_id": "ses_d04b", "absolute_expires_at": "2026-11-24T12:00:00Z" },
  "user": { "user_id": "usr_7f82", "role": "learner" }
}
```

Token strings above are illustrative. Login and refresh return this shape over HTTPS with `Cache-Control: no-store`. The Android app keeps the access token in memory and the refresh token in secure device storage excluded from backup. The app must not put tokens in `SharedPreferences` without encryption, logs, intents, or saved Activity state. The product spec names Expo SecureStore, which does not apply to this native Java project; the storage implementation needs a native Android choice while preserving `SES-13`'s security intent.

## 4. Error contract

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Vui lòng kiểm tra thông tin đã nhập.",
    "fields": { "username": "Giá trị không hợp lệ." },
    "retry_after_at": null,
    "request_id": "req_1f8a"
  }
}
```

`fields` and `retry_after_at` are omitted when irrelevant. `request_id` is for support and contains no secret. No endpoint returns an OTP, password, refresh hash, or another user's account data.

| HTTP | Stable code | Client action |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Show field errors; keep entered values except passwords when leaving the flow. |
| 401 | `INVALID_CREDENTIALS` | Show exactly “Thông tin đăng nhập không hợp lệ” for unknown account, wrong password, lock, or login rate limit. The FE code, message, and response length must not distinguish these causes. A generic `retry_after_at` is allowed only when it does not disclose account status. |
| 401 | `SESSION_EXPIRED`, `SESSION_REVOKED`, `SESSION_INVALID` | Clear local tokens and ask for login. |
| 401 | `REFRESH_REUSE_DETECTED` | Clear local tokens and show the separate security state. |
| 403 | `FORBIDDEN` | Do not show or permit the protected operation. |
| 404 | `NOT_FOUND` | Use for a session that is not owned or is not visible, without exposing its owner. |
| 409 | `CONTACT_ALREADY_LINKED`, `IDEMPOTENCY_KEY_REUSED`, `STATE_CONFLICT` | Show an action specific message; never merge accounts automatically. |
| 410 | `CHALLENGE_EXPIRED`, `CHALLENGE_USED` | Restart the applicable verification step. |
| 422 | `OTP_INVALID`, `OTP_ATTEMPTS_EXHAUSTED` | Keep the same account flow; after the fifth failure require a new challenge. |
| 429 | `RATE_LIMITED` | Show retry time for OTP/contact requests; login still uses `INVALID_CREDENTIALS` per `AUTH-02`. |
| 503 | `DELIVERY_UNAVAILABLE` | Keep contact unverified or reset unfinished; retry under the existing limits. |

For password recovery **before OTP verification**, do not expose whether an account or contact exists. The same generic accepted response is returned for valid and invalid identity input. Codes for wrong OTP are returned only after a challenge has been established. All authorization checks and rate limits run in the backend.

## 5. Endpoint inventory

All paths below are relative to `/api/v1`. `public` means no bearer token; it does not mean no rate limit. `self` means the bearer token's user. All `POST`, `PATCH`, and `DELETE` calls require `Content-Type: application/json` when they have a JSON body.

| ID | Method and path | Auth | Success | Purpose and spec mapping |
|---|---|---|---|---|
| API-U01 | `POST /users` | Public | `201` account | Register learner; `USR-01`, `ACC-01`–`ACC-04`. |
| API-U02 | `POST /auth/login` | Public | `200` token response | Authenticate and create session; `USR-02`, `AUTH-01`–`AUTH-04`, `SES-01`. |
| API-U03 | `POST /auth/refresh` | Refresh token | `200` token response | Rotate tokens on the same session; `USR-12`, `SES-11`. |
| API-U04 | `GET /auth/session` | Self | `200` session + user | Validate current access token and session, useful after restart if access token is still in memory; `SES-04`, `SES-13`–`SES-16`. |
| API-U05 | `POST /auth/logout` | Self | `204` | Revoke current session and token family; `USR-03`. |
| API-U06 | `GET /me` | Self | `200` account | Read own account and contact states; `USR-06`. |
| API-U07 | `PATCH /me` | Self | `200` account | Edit allowed non-contact profile fields; `USR-07`, `VER-09`. |
| API-U08 | `POST /me/password-change` | Self + current password | `204` | Change password and revoke all sessions; `USR-05`, `SES-06`. |
| API-U09 | `GET /me/sessions` | Self | `200` sessions | List live sessions; `USR-09`, `SES-01`–`SES-03`. |
| API-U10 | `DELETE /me/sessions/{session_id}` | Self | `204` | Revoke owned session; `USR-10`, `SES-03`–`SES-04`. |
| API-U11 | `POST /me/sessions/revoke-all` | Self | `204` | Atomically revoke all sessions; `USR-11`, `SES-05`. |
| API-U12 | `POST /auth/password-reset/challenges` | Public | `202` generic result | Send Gmail email OTP; `USR-04`, `REC-01`–`REC-03`. |
| API-U13 | `POST /auth/password-reset/challenges/{challenge_id}/resend` | Public | `202` generic result | Resend under shared channel/account/contact limits; `REC-03`, `REC-06`. |
| API-U14 | `POST /auth/password-reset/challenges/{challenge_id}/verify` | Public | `200` reset grant | Consume OTP, grant 5 minute one time reset right; `REC-04`. |
| API-U15 | `POST /auth/password-reset/complete` | Reset grant | `204` | Set password and atomically revoke all sessions and recovery challenges; `REC-05`. |
| API-E01 | `POST /me/contacts/email-verifications` | Self | Challenge | Send an OTP to the saved Gmail address. |
| API-E02 | `POST /me/contacts/email-verifications/{challengeId}/resend` | Self | Challenge | Resend subject to verification limits. |
| API-E03 | `POST /me/contacts/email-verifications/{challengeId}/verify` | Self | Verification result | Consume `code` and mark the saved Gmail verified. |
| API-U19 | `POST /me/contacts/changes` | Self + current password | `202` pending change | Create a pending Gmail change; `USR-16`, `VER-01`, `VER-08`. |
| API-U20 | `POST /me/contacts/changes/{changeId}/verify` | Self, initiating session + OTP | `200` verified | Complete Gmail change and revoke sessions. |
| API-U21 / API-U22 | Google Link routes removed | — | — | Legacy Google identity rows are cleaned up on account deletion. |
| API-U23 | `POST /me/activity` | Self | `204` | Signal an active foreground interaction, at most once per minute while reading/typing without another request; `SES-09`–`SES-10`. |
| API-T01 | `GET /topics` | Public | `200` `{ "topics": [{ "id", "label", "sort_order" }] }` | Return onboarding topics ordered by `sort_order`; the IDs are the values accepted in `PUT /me/preferences.topic_ids`. |
| API-T02 | `GET /bands` | Public | `200` `{ "bands": [{ "id", "label", "sort_order" }] }` | Return selectable bands ordered by `sort_order`; `PUT /me/preferences.band` receives the selected band `id`. |

There is no public admin registration endpoint. Admin creation/lock/unlock is an operational interface outside this first learner contract. Any admin route must still check `role` and live session at the backend. Google linking is not a login method in this contract.

## 6. Payloads and behavior by flow

### 6.1 Registration and login (`API-U01`–`API-U05`)

`POST /users` request:

```json
{
  "username": "minh_learner",
  "password": "<user-entered password>",
  "email": null
}
```

The backend validates the username, creates a stable user ID and returns the learner account. Gmail is optional and starts unverified. Android calls login before onboarding.

`POST /auth/login` request:

```json
{
  "username": "minh_learner",
  "password": "<user-entered password>",
  "device_label": "Samsung A54",
  "platform": "android"
}
```

The success response is §3.2. Backend account/IP throttling is exactly `AUTH-01`: 5 consecutive failures per account in 15 minutes cause a 15 minute pause; at most 20 requests per IP in 10 minutes. Failure uses the indistinguishable response in §4. The app routes to onboarding or Home according to the separate onboarding preference state after login, not directly from a local button tap.

`POST /auth/refresh` request:

```json
{ "refresh_token": "opaque-refresh-token" }
```

It returns a new access token and **new refresh token** for the same session, invalidating the old refresh token. The server checks the session before rotating and atomically handles concurrent refresh/revoke. Reuse of an old refresh token revokes its family and session. The Android client coordinates simultaneous 401s into one refresh attempt and persists the replacement refresh token before releasing waiting requests. `GET /auth/session` does not create a new session or update activity. `POST /auth/logout` needs server confirmation before the UI claims logout succeeded; after confirmation the app deletes its tokens.

### 6.2 Profile, sessions, and password change (`API-U06`–`API-U11`)

`PATCH /me` accepts only non-contact profile fields, initially `display_name`. The final set and validation policy are an open decision in §8. Email or `verified_at` cannot be edited here. Gmail changes use API-U19 followed by API-U21 and API-U22. `POST /me/password-change` accepts `{ "current_password": "...", "new_password": "..." }`. A successful change invalidates even the current session, so the Android app clears tokens and returns to login.

`GET /me/sessions` returns `{ "sessions": [<§3.1 session>] }`. `DELETE /me/sessions/{session_id}` returns `404 NOT_FOUND` for an unowned/nonvisible ID. If the chosen ID is the current session, the app clears its tokens after success. `POST /me/sessions/revoke-all` must be atomic against a simultaneous refresh and ends the current session as well.

### 6.3 Password recovery (`API-U12`–`API-U15`)

Start request:

```json
{
  "channel": "gmail",
  "login_identifier": "minh_learner",
  "contact": "minh@gmail.com"
}
```

The recovery channel is `gmail`. Use the username and current saved Gmail, even if Gmail has yet to be verified. The start endpoint returns a generic message and challenge ID for matched and unmatched requests. A pending replacement Gmail cannot receive a password reset OTP.

Verify request is `{ "otp": "123456" }`. A successful `API-U14` response is `{ "reset_grant": "opaque-one-time-grant", "expires_at": "2026-10-25T12:05:00Z" }`. The grant is held only in memory and can call **only** `API-U15`; it cannot authorize `/me` or learning APIs. Complete request is `{ "reset_grant": "...", "new_password": "..." }`. Completion consumes the grant, changes the password, invalidates all recovery challenges, and revokes all sessions in one transaction. The app then asks for login; it does not log in automatically.

OTP rules: six digits, five minute life, at most five wrong attempts; resend after at least 60 seconds, no more than five sends per hour aggregated by account and contact, plus IP limit. Resend replaces the previous OTP and does not reset hourly counters. A fifth wrong attempt invalidates the challenge. The server stores only a secret protected verification value, never the raw OTP in logs or response.

### 6.4 Gmail verification and change

For the current Gmail, API-E01–E03 send an OTP, allow resend and verify it with `{"code":"<otp>"}`. Password recovery uses its own challenge and the field `otp`.

**Current source contract.** Backend and Android use OTP for Gmail changes. The flow reuses Gmail delivery, OTP generation, expiry, attempt limits and resend throttling. Each code has purpose `contact_change` and is bound to the `change_id`, account, initiating session and candidate Gmail. A code sent for verification or password recovery cannot complete a Gmail change.

| Endpoint | Behavior |
|---|---|
| `POST /me/contacts/changes` | Accept `kind=email`, `new_value` and `current_password`. Return `202` with `change_id`, `masked_value`, `expires_at`, `resend_after_at` and `verification_method=email_otp`. |
| `POST /me/contacts/changes/{changeId}/resend` | Send a replacement code to the same candidate and invalidate the previous one. Preserve the rate limits and pending-change expiry. Return `202` with the same response fields. |
| `POST /me/contacts/changes/{changeId}/verify` | Accept `{"code":"<otp>"}`. Recheck contact ownership, replace Gmail and revoke account sessions atomically. Return `200 {"verified":true}`, then Android returns to login. |

The current Gmail remains active for recovery until the change succeeds. Before enabling the Android action, test success, expiry, wrong code, resend invalidation, cross-purpose rejection, duplicate Gmail, one-time completion, session revocation and password recovery through the new Gmail.

### 6.5 Activity signal (`API-U23`)

The app sends this only while foregrounded and after a new active interaction during reading/typing when no other authenticated active API request was sent, at most once per minute. The backend uses **server receipt time** and the current session. Opening the app, background sync, push, refresh, or passive audio does not extend idle expiry. A failed/offline signal is not queued indefinitely to extend a session later.

## 7. Android Retrofit integration boundary

Android uses Retrofit for account and learning APIs. Gmail verification and recovery are wired in the UI. The contact-change verify declaration is legacy and the OAuth completion UI is pending. Onboarding reads topics and the six live bands from the API.

This section describes the client boundary; the contract document itself does not provide a deployed endpoint.

## 8. Assumptions, open decisions, and delivery risks

| ID | Type | Item | Impact / action |
|---|---|---|---|
| DEC-U01 | Decided | Backend uses Java Spring Boot and PostgreSQL; production base URL is `https://doangay.duckdns.org/api/v1/`. | Use the public HTTPS URL in Android builds. |
| DEC-U02 | Open decision | Username/password validation policy, allowed `profile` fields, and exact contact formats are not specified. | Agree rules before coding validation or FE error text. |
| DEC-U03 | Open decision | Registration currently proposes **no automatic login**. | Confirm whether registration should instead establish a session; either choice must preserve `SES-01` and authenticated onboarding. |
| DEC-U04 | Open decision | Native Android secure refresh-token storage choice and backup exclusion implementation. | Choose and test against `SES-13`–`SES-15`; Expo SecureStore wording in the spec is stale for this Java app. |
| DEC-U05 | Implemented locally | Use a separate OTP purpose for Gmail changes, with shared Gmail delivery and resend logic. | Keep the current address until proof succeeds; see §6.4. |
| DEC-U06 | Decided | Gmail change uses OTP. Google Link routes were removed. | Verify SMTP delivery end-to-end on the deployed environment. |
| DEC-U07 | Open decision | Backend retention of idempotency keys and audit events beyond the proposed minimum, plus privacy/retention policy. | Agree operational policy before production. |
| RISK-U01 | High × High | Refresh race or reuse handling can wrongly sign users out or permit revoked sessions. | Atomic backend token-family updates; client single-flight refresh; test `AC-USR-03`, `AC-USR-11`, `AC-USR-23`, `AC-USR-27`. |
| RISK-U02 | Medium × High | Login and recovery differences can reveal account existence. | Same login failure code/body behavior and generic preverification recovery result; test `AC-USR-25` and `AC-USR-17`. |
| RISK-U03 | Medium × High | SMTP delivery may be delayed or fail. | Keep contact unverified until OTP verification succeeds. |

## 9. Acceptance map and next implementation slice

| Contract area | Product acceptance references | First integration check |
|---|---|---|
| Registration/login | `AC-USR-19`, `AC-USR-22`, `AC-USR-25` | Register creates learner only; login returns one live session; identical failure presentation. |
| Session lifecycle | `AC-USR-01`–`AC-USR-06`, `AC-USR-11`–`AC-USR-15`, `AC-USR-23`, `AC-USR-27` | Restart restores the **same** session; revoke and refresh race cannot restore it. |
| Profile/contact | `AC-USR-07`–`AC-USR-10`, `AC-USR-20`–`AC-USR-24` | Contact stays pending until verified; another user's contact cannot be claimed. |
| Recovery | `AC-USR-16`–`AC-USR-18`, `AC-USR-26` | OTP purpose/expiry/attempt limits hold; reset invalidates recovery challenges and revokes all sessions. |

Next verification: exercise contact change with a QA provider, including proof of the new Gmail and session revocation.
