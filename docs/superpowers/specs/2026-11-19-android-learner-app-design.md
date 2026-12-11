# Android learner app completion design

## Goal and scope

Complete the existing Java Android learner app against the contracts in
`~/server_english_app/server_english_app_stage`. The app will use the backend as
the source of truth for learner identity, lesson content and progress. This work
covers learner-facing flows: onboarding, catalog and lesson attempts, vocabulary,
listening, writing and revisions, review, history, progress, ranking, and the
account/session screens already present in the app. The content administration
screens and backend implementation are out of scope.

Existing uncommitted Android changes are in progress and must be preserved and
reviewed as part of the implementation. They are not assumed correct solely
because they are present.

## Architecture and data flow

Keep the current Activity-based UI. Retrofit interfaces describe endpoint
contracts, repositories own authenticated requests and response/error handling,
and Activities render loading, success, empty, and retryable error states. Add
focused API DTOs/services where needed instead of placing network behavior in
views. Backend responses remain authoritative; local preferences may retain
non-secret attempt IDs and idempotency keys to resume/retry a request, but must
not claim server progress that has not been confirmed.

Learning attempts follow the Learning API contract: open/resume an attempt,
persist vocabulary/listening/writing drafts, report completed audio playback,
submit listening with a stable idempotency key, reveal transcript only from the
successful submission response, submit required writing, then display backend
completion and feedback states. Revisions remain bounded by backend rules.
Catalog and history use stable lesson IDs and backend learner status rather than
local demo data.

Review screens use Review API responses for due milestones, eligibility,
answers, submissions, completion, and awarded points. Progress and ranking use
Progress API responses, including the week/month/all-time periods, server
rankings, points, streaks, and public aliases. Account flows continue through
User API and preserve secure token/session handling; unsupported provider flows
must show an unavailable state rather than report success.

## Error handling and security

All learner data requests use the current bearer session. Do not send a learner
ID to select backend data. Preserve refresh-token rotation behavior and do not
retry non-idempotent submissions without their stable idempotency key. On network
failure, retain retryable drafts and show that synchronization is pending; on
expired/revoked session, route through the existing session-expiry flow. Do not
surface transcript, answer keys, AI feedback, or completion before the relevant
backend response permits it. Keep secrets out of ordinary preferences and logs.

## Delivery and acceptance

Implement in small slices that follow the existing app and API contract:

1. Audit and finish the in-progress lesson attempt, vocabulary, listening,
   writing, completion, and history integration.
2. Connect catalog/home, review, progress, and ranking to their learner APIs;
   remove misleading prototype/demo success paths in these flows.
3. Close remaining learner account/session gaps supported by the User API and
   make unsupported external-provider cases explicit.
4. Review the whole learner navigation for dead ends and backend/local state
   mismatches.

Acceptance requires each supported flow to render backend loading, success,
empty, and failure states; recover an open attempt after process recreation;
avoid duplicate submissions on retry; respect backend gating of transcript and
lesson completion; and display server-derived progress, ranking, and review
eligibility. Compile the Android app and inspect the final diff. Do not change
the backend contract to accommodate a client shortcut.

## Constraints and assumptions

- The staged backend contracts and product specification are authoritative.
- Target learner app completion; admin content-management UI is excluded.
- Do not invent server-side endpoints or silently substitute local demo data.
- The backend deployment base URL and real provider credentials are environment
  configuration; they are not embedded in source code.
- No claim of integration with a live server is made without a configured,
  reachable deployment.
