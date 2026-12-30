---
name: TokenWatch
description: A departures board for AI subscription limits, ranked by what runs out first.
colors:
  concourse-ground-light: "#ECEBE6"
  concourse-raised-light: "#F6F5F1"
  concourse-raised-high-light: "#DEDCD5"
  sign-ink: "#111111"
  ink-muted-light: "#5B5A54"
  rim-light: "#8A887F"
  hairline-light: "#CFCDC5"
  track-light: "#D9D7CF"
  alert-rose-light: "#C4243A"
  alert-slip-light: "#FADADF"
  on-alert-slip-light: "#5C0C1A"
  concourse-ground-dark: "#121311"
  concourse-raised-dark: "#1B1C1A"
  concourse-raised-high-dark: "#262724"
  ink-dark: "#F1F0EA"
  ink-muted-dark: "#A3A198"
  rim-dark: "#6E6D66"
  hairline-dark: "#2A2B28"
  track-dark: "#2B2C29"
  alert-rose-dark: "#FF5468"
  alert-slip-dark: "#3A1419"
  on-alert-slip-dark: "#FFD6DC"
  bar-dark: "#000000"
  band-claude: "#E89A7B"
  band-codex: "#3CCB9C"
  band-gemini: "#8DB8FF"
  band-copilot: "#B79CFF"
  band-grok: "#99A1AE"
  band-antigravity: "#E3C44F"
  band-antigravity-claude: "#B4D667"
  line-claude-light: "#C15F3C"
  line-codex-light: "#0A7F62"
  line-gemini-light: "#2F6FD6"
  line-copilot-light: "#8250DF"
  line-grok-light: "#55606E"
  line-antigravity-light: "#846500"
  line-antigravity-claude-light: "#4F7A1A"
  line-claude-dark: "#E08B6B"
  line-codex-dark: "#3CCB9C"
  line-gemini-dark: "#6FA8FF"
  line-copilot-dark: "#A371F7"
  line-grok-dark: "#B4BFCC"
  line-antigravity-dark: "#E3C44F"
  line-antigravity-claude-dark: "#B4D667"
typography:
  monumental:
    fontFamily: "Inter"
    fontSize: "64sp"
    fontWeight: 700
    lineHeight: "60sp"
    letterSpacing: "-2.5sp"
    fontFeature: "tnum"
  numeral:
    fontFamily: "Inter"
    fontSize: "30sp"
    fontWeight: 700
    lineHeight: "32sp"
    letterSpacing: "-0.8sp"
    fontFeature: "tnum"
  headline-medium:
    fontFamily: "Inter"
    fontSize: "26sp"
    fontWeight: 700
    lineHeight: "30sp"
    letterSpacing: "-0.6sp"
    fontFeature: "tnum"
  headline-small:
    fontFamily: "Inter"
    fontSize: "22sp"
    fontWeight: 700
    lineHeight: "26sp"
    letterSpacing: "-0.4sp"
    fontFeature: "tnum"
  title-large:
    fontFamily: "Inter"
    fontSize: "20sp"
    fontWeight: 700
    lineHeight: "24sp"
    letterSpacing: "-0.3sp"
    fontFeature: "tnum"
  band-title:
    fontFamily: "Inter"
    fontSize: "15sp"
    fontWeight: 700
    lineHeight: "20sp"
    fontFeature: "tnum"
  body-large:
    fontFamily: "Inter"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
    fontFeature: "tnum"
  body-medium:
    fontFamily: "Inter"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
    fontFeature: "tnum"
  body-small:
    fontFamily: "Inter"
    fontSize: "12sp"
    fontWeight: 400
    lineHeight: "16sp"
    fontFeature: "tnum"
  label-large:
    fontFamily: "Inter"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
    fontFeature: "tnum"
  label-medium:
    fontFamily: "Inter"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
    fontFeature: "tnum"
  field-label:
    fontFamily: "Inter"
    fontSize: "10sp"
    fontWeight: 600
    lineHeight: "12sp"
    letterSpacing: "1.3sp"
    fontFeature: "tnum"
rounded:
  sign: "0dp"
  hair: "2dp"
  plate: "3dp"
  slip: "4dp"
  widget: "20dp"
spacing:
  board-gutter: "16dp"
  header-gutter: "20dp"
  band-gap: "6dp"
  pass-gap: "14dp"
  band-inset: "10dp 12dp 9dp"
  section-top: "18dp"
  section-bottom: "26dp"
  touch: "48dp"
components:
  sign-band:
    backgroundColor: "{colors.track-light}"
    textColor: "{colors.sign-ink}"
    typography: "{typography.numeral}"
    rounded: "{rounded.sign}"
    height: "56dp"
  sign-band-changed:
    backgroundColor: "{colors.sign-ink}"
    textColor: "{colors.band-codex}"
    rounded: "{rounded.sign}"
    height: "56dp"
  boarding-pass:
    backgroundColor: "{colors.band-grok}"
    textColor: "{colors.sign-ink}"
    typography: "{typography.monumental}"
    rounded: "{rounded.sign}"
    padding: "16dp"
  pictogram-plate:
    backgroundColor: "{colors.sign-ink}"
    rounded: "{rounded.sign}"
    size: "26dp"
  alert-tag:
    backgroundColor: "{colors.alert-rose-light}"
    textColor: "{colors.concourse-ground-light}"
    typography: "{typography.field-label}"
    rounded: "{rounded.sign}"
    padding: "3dp 6dp"
  stale-stamp:
    backgroundColor: "{colors.concourse-ground-light}"
    textColor: "{colors.alert-rose-light}"
    typography: "{typography.field-label}"
    rounded: "{rounded.sign}"
    padding: "1dp 4dp"
  plate-button-filled:
    backgroundColor: "{colors.sign-ink}"
    textColor: "{colors.concourse-ground-light}"
    typography: "{typography.label-large}"
    rounded: "{rounded.plate}"
    padding: "12dp 22dp"
    height: "48dp"
  plate-button-outline:
    textColor: "{colors.sign-ink}"
    typography: "{typography.label-large}"
    rounded: "{rounded.plate}"
    padding: "12dp 22dp"
    height: "48dp"
  plate-button-quiet:
    textColor: "{colors.sign-ink}"
    typography: "{typography.label-large}"
    rounded: "{rounded.plate}"
    padding: "12dp 12dp"
    height: "48dp"
  sign-bar:
    backgroundColor: "{colors.sign-ink}"
    textColor: "{colors.concourse-raised-light}"
    typography: "{typography.label-medium}"
    height: "68dp"
  sign-bar-dark:
    backgroundColor: "{colors.bar-dark}"
    textColor: "{colors.ink-dark}"
    typography: "{typography.label-medium}"
    height: "68dp"
  errata-slip:
    backgroundColor: "{colors.alert-slip-light}"
    textColor: "{colors.on-alert-slip-light}"
    typography: "{typography.body-small}"
    rounded: "{rounded.plate}"
---

# Design System: TokenWatch

## Overview

**Creative North Star: "The Concourse Departures Board"**

TokenWatch is read the way a traveller reads a departures board: from across the room, in one glance, for one answer. The riskiest limit is issued as a boarding pass in its provider's band colour, with a perforated stub holding the percent left at 64sp. Below it, every quota window of every connected provider hangs as one sign band, ranked by what runs out first. A band's coloured length is what's left; the empty track behind it is what's been used. Nothing is a card, nothing floats, nothing glows.

The material is signage: a pale stone ground (light) or near-black ground (dark), black sign type, square black pictogram plates holding each provider's mark, flat panels and hairline seams. Colour carries identity. Each provider keeps its own band colour (Claude terracotta, Codex green, Gemini blue, Copilot violet, Grok steel), so the board reads by colour before the type is read. The one exception is alert rose, which is kept for alerts only.

Density is high but legible. Bands are at least 56dp tall with 6dp seams, figures are tabular so nothing jitters as readings update, and every row grows with large text instead of clipping. Motion has mass. Bands slide to new lengths on a spring with a little overshoot, and the board re-ranks rows in place. Under Remove animations, everything lands at once.

**Key Characteristics:**
- One boarding pass for the limit that runs out next, then one ranked band per quota window.
- Provider-coloured fill is what's left, and the empty track is what's used.
- One face (bundled Inter), tabular figures everywhere.
- Flat sign panels, hairline seams, square black pictogram plates; no cards, shadows or rings.
- Alert rose only for past-line and near-line tags, the STALE stamp, alert ticks and failed-read slips.
- Honest gaps: a missing reading shows "–" or "unavailable", never 0%.

## Colors

A neutral stone-and-black signage palette with five provider band colours that carry identity, and one rose kept back for alerts.

### Primary
- **Sign Ink** (sign-ink): Black type on every band and on the pass, the pictogram plate behind every provider mark, the track of a changed row, and the light theme's text, filled buttons and bottom bar. It is the same black in both themes wherever it sits on a band or plate.
- **Concourse Chalk** (ink-dark): The dark theme's text, filled-button plate and the bar's selected tab.

### Secondary: provider bands
- **Claude Terracotta** (band-claude), **Codex Green** (band-codex), **Gemini Blue** (band-gemini), **Copilot Violet** (band-copilot), **Grok Steel** (band-grok), **Antigravity Gold** (band-antigravity), **Antigravity Claude Lime** (band-antigravity-claude): The fill of each sign band, the whole boarding pass, the mini bands on Accounts, the widget bands, and the launcher icon's bands. They are identical in both themes and light enough that Sign Ink reads on them at 7:1 or better. Grok's mark is black and white, so its band is steel.

### Tertiary: provider lines
- **Provider lines** (line-*-light / line-*-dark): Each provider's brand hue, tuned per ground for at least 3:1. They are used only for lines and marks drawn directly on the ground, such as the history chart. Never use a line colour as a band fill, or a band colour as a line on the ground.
- **Picked colours**: Settings can replace an account's band and line with a chosen hue and strength. Lightness is never offered: the band takes the deepest shade Sign Ink reads on at 7:1, and the line on the light ground the brightest shade that keeps 3:1.

### Neutral
- **Concourse Ground** (concourse-ground-light / concourse-ground-dark): Screen background, the header and the pass's punched notches.
- **Raised** / **Raised High** (concourse-raised-* / concourse-raised-high-*): Dialog slips and the toggle's lit body. The light raised tone is also the text colour on the light sign bar.
- **Track** (track-light / track-dark): The empty part of every band (what's used), plus the mini-band and spinner tracks.
- **Ink Muted** (ink-muted-light / ink-muted-dark): Secondary text, column heads, the header's "all read … ago" note, and unselected tabs (the dark muted tone is used on both bars).
- **Rim** (rim-light / rim-dark): Alert ticks while clear, dashed frames, outline plates and selector borders.
- **Hairline** (hairline-light / hairline-dark): The 1dp seam between sections.
- **Bar Black** (bar-dark): The dark theme's bottom sign bar. The light theme's bar is Sign Ink.
- **Alert Rose** (alert-rose-light / alert-rose-dark), **Alert Slip** and **On Alert Slip** (alert-slip-* / on-alert-slip-*): See the rule below.

### Named Rules
**The Held-Back Rose Rule.** Alert rose fills a shape in two places only: the pass's PAST YOUR LINE / NEAR YOUR LINE / NEARLY OUT / LAST READING tag, and the errata slip under a failed read (in its slip tint). Elsewhere it is ink only: the STALE stamp's type and border, an alert tick once a reading is past the line, lapsed-connection status text, and the widget numeral past the line. It never decorates.

**The Own Colour Rule.** A provider is always its own band colour. Never use a shared brand accent or yellow in its place, and never recolour a band to show state. State is carried by the frame, the stamp, the tick and the changed-row inversion.

**The Changed Row Rule.** A row whose percent left moved by a point or more since the user last looked holds its track in Sign Ink in both themes, with its type in the band colour, until the user leaves the board. The fill still shows the band colour, with black type over it.

## Typography

**Display Font:** Inter (bundled: Regular, Medium, SemiBold, Bold)
**Body Font:** Inter
**Label/Mono Font:** Inter, with tabular figures (`tnum`) on every style

**Character:** One sign face, set heavy and tight for titles and figures and regular for prose, like a gate board's lettering. Figures are tabular everywhere, so percentages and countdowns never shift width as they update.

### Hierarchy
- **Monumental** (700, 64sp/60sp, -2.5sp): The pass stub's percent, the one monumental figure on screen. It drops to 46sp when three digits must fit the 124dp stub, and the "%" is set in headline-small beside it.
- **Numeral** (700, 30sp/32sp, -0.8sp): Each band's percent, right-aligned. It rolls vertically in the direction the value moved.
- **Headline** (700, 26sp top-level / 22sp nested): Screen titles in the header and message-state titles.
- **Title Large** (700, 20sp/24sp, -0.3sp): The pass headline ("Codex weekly runs out next", with balanced line breaks), section headings and dialog titles.
- **Band Title** (700, 15sp): The provider or window name on a band.
- **Body** (400, 16 / 14 / 12sp): Prose, the verdict sentence, and band meta lines ("Weekly · back in 4h 25m"), which wrap to two lines rather than cut.
- **Label** (500, 14 / 12sp; 600 on buttons and the selected tab): Button labels, pass fact values, tab labels, the rank number at 70% ink.
- **Field Label** (600, 10sp/12sp, +1.3sp tracking, uppercase): Pass field names (PLAN, BACK, YOUR LINE, LEFT), the board's column heads (# / LIMIT / LEFT), the alert tag and the STALE stamp.

### Named Rules
**The One Face Rule.** Inter is the only face. Hierarchy comes from weight, size and tracking. No second family, condensed face or system display font.

**The Field Label Rule.** Uppercase tracked labels name a field on the pass, a board column, a tag or a stamp. Each one sits directly on the value it labels. Never use one as a decorative heading above a section.

## Layout

The board is a single column with a 16dp gutter, under a 64dp header with a 20dp gutter that carries the title and, at the right, the honest freshness note ("all read 9 hours ago", or "oldest read …" when any reading is stale). The pass comes first with 14dp below it. Errata slips for failed reads come next, then the column head row (# 26dp / LIMIT fills / LEFT end-aligned), then the bands with 6dp seams between them. Bands are ranked by least left, with ties broken by provider order. Windows with no reported percent follow unranked and are never treated as 0%. Providers with nothing to show come last as dashed empty rows. Rank numbers are two digits ("01").

The pass is a row: facts on the left in a 16dp inset, with an 18dp gap between facts that wrap to new lines at large text sizes. A fixed 124dp stub sits on the right behind a perforation. Sections elsewhere use a hairline rule, 18dp top and 26dp bottom padding, and a 14dp stack. Every drawn control has a touch target of at least 48dp. Scrolling content ends above the sign bar via the bar's padding, and the layout is edge-to-edge.

Pull-to-refresh opens a 72dp gap above the content and hangs a small band spinner in it, so the spinner never covers a row. There is no overscroll stretch. Lists stop at their edge.

## Elevation & Depth

Flat. There are no shadows anywhere: no elevation tints, no glass, no glow. Depth comes from tone and from inversion. The ground sits under raised panels (dialog slips), coloured bands sit over their track, and the black sign bar anchors the bottom. Separation comes from a 1dp hairline seam or a 6dp gap of ground, never from a lifted surface.

### Named Rules
**The Seam, Not Shadow Rule.** If two things need separating, use a hairline or a gap of ground. A shadow, a card container or a ring gauge is never the answer.

## Shapes

Sign panels are square: bands, the pass, pictogram plates, tags, stamps and the sign bar have 0dp corners. Controls are a hair softer: plate buttons, selector and toggle at 3dp, the bar's sliding tab rule and the glyph button's press area at 2dp, the dialog slip at 4dp. The home-screen widget panel takes the launcher's 20dp corner. The pass is the one cut silhouette, with two 7dp punched notches in the ground colour at the top and bottom of the perforation, joined by a dashed tear line (5dp dash, 4dp gap, 2dp, Sign Ink). Dashed frames (1.5dp, 5dp dash / 4dp gap, rim colour) mean "no live reading": stale bands and empty rows.

## Components

### Sign Band (signature)
One quota window as a hung sign, at least 56dp tall and full width. From left: a two-digit rank at 70% ink, a 26dp pictogram plate, the band title and meta line, and the percent in Numeral at the right. The band colour fills from the left to the percent left, over the theme track. Text is drawn twice and clipped at the fill edge: Sign Ink over the colour, and theme ink over the track. The alert line is a pair of 3×9dp notches at the band's top and bottom edges (so it never crosses the type). The notches are in rim colour while clear and alert rose once past the line.
- **Changed:** The track becomes Sign Ink in both themes, the type over it takes the band colour, and the meta line gains "changed". It holds until the board is left.
- **Stale:** The band stays opaque at full colour, so the type keeps its contrast. A dashed rim frame, a STALE stamp beside the title and "read X ago" in the meta line carry the state. This applies after a failed read, a lapsed connection, a reading older than an hour, or a reset that has passed since the read.
- **Missing:** No fill. The percent reads "–" and the screen reader says "percentage not reported".
- **Motion:** The fill springs to its new length (damping 0.62, low stiffness), and rows slide to their new rank. Both snap under Remove animations.

### Boarding Pass (signature)
The pass is issued for the first ranked band with a real reading. It is the full band colour with a 30dp plate, the "runs out next" headline, fact pairs (PLAN only when the page reports it, BACK, YOUR LINE, falling back to "not shown" / "alerts off"), an optional alert-rose tag, and the perforated 124dp stub with LEFT over the Monumental percent. Tapping it opens the provider. Its accessibility node reads the verdict sentence and offers a "Refresh usage" action.

### Pictogram Plate
A provider mark at 60% of the plate size on a square Sign Ink plate: 26dp on bands, 28dp on Accounts, 30dp on the pass, 16dp in widgets. Monochrome marks (Codex, Copilot, Grok, Antigravity) are tinted white. When the provider isn't connected, the plate stays black and the mark dims to 45%.

### Empty Row
A provider with no band to hang: a dashed frame on the ground, a muted plate, the name and a note ("Not connected", "Couldn't read usage", "Nothing reported yet"), and "–" in the Numeral slot.

### Buttons (Plate Buttons)
- **Shape:** Barely softened plates (3dp), at least 48×48dp.
- **Filled:** An ink plate with a ground-coloured SemiBold label (12dp × 22dp padding). Used for the one main action in a view.
- **Outline:** A 1dp border at 55% ink. Used for secondary actions.
- **Quiet:** Plain SemiBold sign text with 12dp padding, no underline. Used for minor actions and dialog dismiss.
- **Press / Focus:** No ripple. Presses wash the control in 9% ink on a spring, keyboard focus draws a 2dp ink frame, and disabled plates drop to 38%.

### Errata Slip
A failed read, hung on the board above the column heads. The alert-slip tint fills a 3dp plate with an alert glyph, the failure message and, if sign-in has lapsed, a quiet "Sign in" plate. The band keeps its last reading underneath.

### Navigation (Sign Bar)
A black sign bar at the bottom, 68dp plus the system inset. It holds four tabs (Usage, History, Accounts, Settings), each a drawn line pictogram over a label. The selected tab is in bar ink (SemiBold) and lifts 2dp, and a 28×3dp ink rule slides along the bar's top edge to it on a spring. Unselected tabs are muted. Nested screens get a 48dp drawn Back glyph in the header instead.

### Controls
- **Scale Selector:** A 48dp row of engraved cells with a 1dp rim, where an ink plate springs to the chosen cell.
- **Toggle:** A 54×32dp square-shouldered lever whose block springs across and fills with ink.
- **Scale Slider:** A ruled scale with a needle and a haptic tick per step.
- **Dialog:** A raised slip (4dp, 1dp rim at 60%) that springs up 48dp from below. It has a quiet dismiss and a filled confirm.

### Home-screen Widget
The light or dark concourse ground on a 20dp panel. Each provider shows its 16dp plate, a 19sp Inter Bold reading ("–" plus "n/a" when unknown), and a band in its band colour over the track. A thin second band shows the weekly window, and the alert line is a 2dp tick. A missing reading draws only the track.

### Launcher Icon
Three sign bands (Grok steel, Codex green, Gemini blue) filled to different lengths over a dark track, on a black sign panel.

### Glyphs
The app's own pictogram set, drawn on a canvas in one 1.6dp round-capped stroke: back, chevron, usage, history, accounts, settings, info, alert and check. Do not use platform or font icons.

## Do's and Don'ts

### Do:
- **Do** give every quota window its own band, ranked least-left first, and issue the pass for the top ranked band with a real reading.
- **Do** fill bands from the left with what's left, in the provider's band colour, over the theme track.
- **Do** keep stale bands opaque. Mark them with the dashed frame, the STALE stamp and "read X ago" instead of fading them.
- **Do** hold a changed row's track in Sign Ink in both themes, with its type in the band colour, until the board has been seen.
- **Do** show a missing reading as "–" or "unavailable", never 0%. Quota windows come from the provider as a list, and plan names come only from the page.
- **Do** keep Sign out of a connected account only on the provider detail screen, behind a confirmation dialog. Accounts offers it only beside Reconnect once a sign-in has lapsed.
- **Do** keep quiet plates as plain sign text without an underline.
- **Do** put every band, plate and numeral on a spring, and gate it on `motionEnabled()` so it lands at once under Remove animations.
- **Do** use tabular figures in every style, and let rows and pass facts grow or wrap at large text sizes rather than clip.

### Don't:
- **Don't** use cards, shadows, rings, ring gauges, thin progress bars or glass. Bands are flat sign panels separated by seams.
- **Don't** use alert rose outside past/near-line tags, the STALE stamp, alert ticks, lapsed status text and the errata slip.
- **Don't** fade a stale band's colour. Faded bands lose the contrast of their type.
- **Don't** add a second typeface or download one. Inter is bundled and is the only face.
- **Don't** use platform ripples, overscroll stretch or stock Material components where a drawn plate, glyph or band exists.
- **Don't** add reasoning tokens to totals, or label subscription cost as anything but "API-equivalent value".
