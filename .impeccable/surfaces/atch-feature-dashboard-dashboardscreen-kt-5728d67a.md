---
version: 1
slug: "atch-feature-dashboard-dashboardscreen-kt-5728d67a"
primary_target: "app/src/main/java/com/tokenwatch/feature/dashboard/DashboardScreen.kt"
related_targets: ["app/src/main/java/com/tokenwatch/feature/providerdetail/ProviderDetailScreen.kt","app/src/main/java/com/tokenwatch/feature/connections/ConnectionsScreen.kt","app/src/main/java/com/tokenwatch/feature/settings/SettingsScreen.kt","app/src/main/java/com/tokenwatch/feature/widget/UsageWidgets.kt"]
---

Scope: everything the user sees: Usage, provider detail, Accounts, Settings, sign-in screen chrome, navigation, dialogs, feedback, transitions, home-screen widgets, launcher and notification icons. Visitor mode: Operate. User pins (2026-10-19): playful and premium; no stock Android/Material element anywhere visible. User pins (2026-12-09): replace the hourglass metaphor; fix uneven rows and empty half-rows; mix Concourse Yellow with Gate Board; use each provider's own colour instead of yellow.
Audience and job: the developer, glancing at a phone beside the keyboard, often in the evening: "am I about to hit a limit, and when does it come back?"
Constraints: system Back and predictive back, edge-to-edge, 48dp targets and accessibility roles on every drawn control; honesty rules from PRODUCT.md; light and dark both first-class (Settings offers System/Light/Dark). Fonts stay the bundled Inter (no new downloads).

## Direction contract

THESIS: The dashboard is a departures board ranked by what runs out first: every quota window is one hung sign band whose coloured length is what's left. It refuses the card-per-provider layout with a ring or thin progress bar, and the hourglass it replaces.

OWN-WORLD: Concourse ground (cool pale stone #ECEBE6 light / near-black #121311 dark), black sign type, square black pictogram plates holding each provider mark. Bands are flat sign panels, 52dp, square-cornered, in the provider's own colour (Codex green, Copilot violet, Gemini blue, Claude terracotta, Grok steel) over an empty track; text is black on the band. Monumental Inter Bold tabular numerals. Rose red only for the alert line, tags and stale stamps. A changed reading inverts its band to black with the provider colour brightened. Hairline seams, never shadows; square plates for every control. No cards, no rings, no glass.

STORY: The visitor reads the pass (which limit runs out next, how much is left, when it's back), scans the ranked board for anything changed or stale, then pulls to re-read.

FIRST VIEWPORT: Title row "TokenWatch" with "all read 7 min ago". A boarding pass in the leading provider's colour: "Next to run out", provider plate and window name, plan / back in / your line facts, an alert tag when near or past the line, and a perforated stub holding the percent at 64sp. Below, a column header (# / Limit / Left) and one band per window across all providers, ranked least-left first, rank number, plate, provider and window, "back in …", percent at 30sp. Disconnected or stale providers follow as dashed rows. Pull-to-refresh is the primary action; the black bench bar with four square glyph tabs sits at the bottom.

FORM: Concourse Yellow (wayfinding-cartography-signage-terminal-yellow-wayfinding) fused with Gate Board (vernacular-ephemera-boarding-pass-and-gate-board), user-mixed from re-roll 1 (bolder), provider colours replacing yellow by user pin. seed:3ae2911cbe40963d. Raises: hairline seams, destructive actions alone (dev console); the leading provider stays lit (title wall); bands carry mass, sliding in with slight overshoot (exposure record). Signature interaction: on a re-read each band's fill slides to its new length with a sprung overshoot and the board re-ranks rows in place; a changed row flips to black and holds until the user has seen it. Remove animations makes these instant.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
