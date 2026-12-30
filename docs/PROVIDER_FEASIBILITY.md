# Provider feasibility (Phase 0)

Fill this in from official documentation before building any real adapter. Every claim needs a
link. Anything not confirmed from official docs stays **UNVERIFIED**. Nothing here has been
verified yet; the app currently runs on sample data only.

| Provider | Candidate source | Auth | Tokens | Quota % | Reset times | Models | Cost | Rate limits | ToS allows 3rd-party? | Status |
|---|---|---|---|---|---|---|---|---|---|---|
| Claude | Subscription usage via OAuth | UNVERIFIED | | | | | | | UNVERIFIED | MOCK |
| Claude | API org usage/cost reports (admin key, backend only) | UNVERIFIED | | | | | | | | MOCK |
| Claude | Claude Code local telemetry (desktop companion) | n/a (local) | | | | | | | | MOCK |
| Codex | ChatGPT/Codex subscription usage via OAuth | UNVERIFIED | | | | | | | UNVERIFIED | MOCK |
| Codex | API org usage/cost (admin key, backend only) | UNVERIFIED | | | | | | | | MOCK |
| Codex | Codex CLI local session data (desktop companion) | n/a (local) | | | | | | | | MOCK |
| Gemini | Subscription quota via Google OAuth | UNVERIFIED | | | | | | | UNVERIFIED | MOCK |
| Gemini | Cloud billing export / monitoring (API usage) | UNVERIFIED | | | | | | | | MOCK |
| Copilot | Signed-in page github.com/settings/billing/ai_usage ("Included credits" card, seen 2026-11-07) | GitHub web sign-in | | used / limit AI credits | date only ("Resets ... on Dec 1, 2026"); time of day UNVERIFIED, read as 00:00 UTC | | | | UNVERIFIED | WEB_PAGE |
| Grok | Signed-in Settings > Usage panel at grok.com/?_s=usage. Address UNVERIFIED: inferred from the `?_s=billing` link xAI's FAQ gives for the same panel; page wording never seen | accounts.x.ai web sign-in (X, Google, Apple) | | weekly percent, UNVERIFIED | relative or date phrase, UNVERIFIED | | | | UNVERIFIED | WEB_PAGE |
| Antigravity | Signed-in Settings > Usage panel at antigravity.google.com/remote?settingsOpen=true&settingsScreen=Usage (seen 2026-12-30, Google AI Pro; under Models until then). At phone width that address stops at the Settings menu, so the reader chooses Usage. The [web app](https://antigravity.google/docs/remote-agents/) is documented for personal accounts on AI Pro and Ultra; what Free and Plus see is UNVERIFIED | Google web sign-in | | percent left, per model group: a [weekly and a five-hour limit](https://antigravity.google/docs/cli/commands/usage/) each | relative ("in 6 days, 20 hours"), whole hours beyond a day; none on an unused limit, nor on the weekly limit while the five-hour one is used up | group names only | | | Using Antigravity OAuth tokens or other credentials inside third-party tools is [forbidden](https://antigravity.google/terms/), so never call its quota API; reading the visible page is not addressed, UNVERIFIED | WEB_PAGE |

## Enabling a real provider

1. Complete its rows above with links.
2. Add its usage page and extraction to `data/web/UsagePageSpec.kt`; payloads go through `SanitizedQuotaPayloadParser`.
3. Report honest `ProviderCapabilities`; the UI adapts automatically.
4. Add a fake page for it to `app/src/test/js/extractionScript.test.js`.
