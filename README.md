# TokenWatch

Kotlin, Jetpack Compose, Material 3, MVVM, Hilt, Room, DataStore, Navigation Compose.
Private Android app that reads subscription quota from the signed-in Claude, Codex, Gemini,
GitHub Copilot, Grok, and Antigravity usage pages. Extracted percentages and reset times stay on-device in Room.

Current version: **1.6.1**. Signed APKs and release notes are on the
[releases page](https://github.com/yashwant-yarra/TokenWatch/releases).

## Run

1. Open this folder in Android Studio (Ladybug or newer) and let Gradle sync. JDK 17+.
2. Run the `app` configuration on a device or emulator with Android 8.0 (API 26) or newer.

Command line: `./gradlew :app:installDebug` and `./gradlew :app:testDebugUnitTest`.
Release builds (`:app:assembleRelease`, `:app:bundleRelease` for Play) need `keystore.properties`;
see `keystore.properties.example`. Debug and release builds are signed with different keys, so
switching a phone from one to the other means uninstalling first, which clears the app's data.

## Connect an account

Open Accounts, select a provider, and sign in inside its private in-app web session. The app reads
only quota percentages, reset times, the plan label, and the signed-in account email where the page
shows one. These stay on the device. It does not read or export passwords,
cookies, tokens, page HTML, or conversation content. Usage is read when you sign in or tap
refresh, and, if you turn on background refresh in Settings, on a schedule using the sign-in saved in
the app. Settings can also notify you when a session or weekly quota reaches a chosen percent;
monthly windows (Copilot's AI credits) use the weekly limit. Grok's reader is unverified: it was
written without seeing a signed-in usage page, so it may report that the page didn't load. Antigravity is read
from its web app (antigravity.google.com), which reports separate limits for its Gemini models and its
Claude and GPT models; finish the web app's introduction once before its usage page appears. One sign-in gives two entries, each with its own
bands, widget meter, alerts and history: "Antigravity" (Gemini) and "Antigravity Claude" (Claude and GPT, which share a limit). If a provider signs you out, its
connection shows as expired with a Reconnect button.

A connected provider also offers **Add another account**. Further accounts are shown as "Claude 2",
"Claude 3" and so on, each with its own private web session, usage, history, and alerts. This needs an
Android System WebView that supports profiles; without one, the button is hidden.

Provider markup changes may require an app update.

## History, widgets, and tile

- **History** keeps every reading on the device for 35 days and charts session windows or
  weekly & monthly windows for all accounts. Further lines of a provider
  (more accounts) share its colour, dashed.
- **Home-screen widgets**: "Current session", "Weekly & monthly", and "Session & weekly" (one row,
  resizable in width: session as the glass, weekly as a bar under it; an account with one limit gets one bar). Widgets draw your alert line
  and turn red past it. Copilot and Grok have no session window, so session widgets leave them out.
  They show one account per provider, the first that's connected, for up to five providers; connected ones get the room first.
  An account with several limits of a kind shows the one closest to running out.
- **Colors**: in Settings, give any account its own color, used on its bands, history line and widgets. Brightness is
  set for you so the text on a band stays readable.
- **Custom widget**: in Settings, pick a style (session, weekly, or both) and up to five accounts to show,
  then add it to the home screen. Added from the launcher's own widget list, it shows the same accounts as
  the built-in widgets, in the "both" style.
- **Widget order**: in Settings, move accounts up or down. Every widget follows it, including ones already placed;
  with more accounts than room, the ones at the bottom are left out.
- **Quick settings tile** showing the window closest to empty; tap it to re-read every connected account.

## Structure

- `domain/` pure Kotlin: models, repository interfaces, aggregations
- `data/` Room cache (single source of truth), validated web extraction, repositories, settings
- `core/` theme, formatting, shared components (quota rows, banners, states)
- `feature/` dashboard, provider detail, history, connections, settings, web session (screen + view
  model each), plus home-screen widgets and the quick settings tile
- `navigation/` bottom-bar nav and routes
- `di/` Hilt modules

## Honesty rules built in

- Every usage field is nullable; missing data shows "unavailable", never a made-up number.
- Quota windows are a list from the provider, not fixed 5-hour/weekly fields.
- Reasoning tokens are shown but never added to totals (usually a subset of output).
- Subscription cost is labeled "API-equivalent value", not spend.
- Scraped values are partial, private-use data and are never presented as official API telemetry.
