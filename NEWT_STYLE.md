# Newt house style

Shared rules for Newt apps, so they look and behave like one family. A new Newt
app should follow this file. The look itself (theme, fonts, shared headers and
outlines) lives in the [Newt library](https://github.com/sec-newt/newt-android-lib).

## Who it's for

The owner has low vision. Readability comes before everything else: large
text, high contrast, big touch targets, and words next to any icon whose
meaning isn't obvious. Calm screens matter too: the fewer things competing
for attention, the easier each one is to find.

## Look

- **Colors:** Tokyo Night on true black (`#050608` background) in dark mode,
  Tokyo Night Day in light mode. Every text color is at least **7:1** contrast
  against its background. Accents: blue `#85ABF8`, purple `#BB9AF7`, cyan
  `#7DCFFF`, green `#9ECE6A` (call/go), red `#FF7A93` (end/danger).
- **Outlines:** one thin blue-to-purple gradient outline style for cards,
  buttons and keys. Colors that mean something (a contact's color, green
  Call, red missed or end) keep their own color.
- **Pressed and "on" states:** fill with the same blue-to-purple gradient,
  with dark text on top.
- **Fonts (bundled, never downloaded):** Chakra Petch for screen titles,
  Atkinson Hyperlegible for names and text, JetBrains Mono for numbers.
  Body and title text is 8% smaller than Material's defaults; the phone's own
  font size still applies on top.
- **Icon:** each app has its own color, never shared, and one big dark symbol
  (Phone: a handset on green), drawn over a faint newt that marks it as a Newt app.
  Telling the apps apart at share-sheet size comes first. All icons are drawn by
  `scripts/make-icon.py` in the template. No glow on the small icon.

## Behavior

- Buttons at least 56dp tall; important ones (Answer, End call) larger, with
  words, not just icons.
- Standard icons can stand alone, with a screen-reader label: back ←, settings ⚙,
  edit ✏, delete 🗑, add +, search, more ⋮, done ✓. Any other icon gets a word.
- Every screen works at 200% text size and with a screen reader; no two
  things on a screen read out the same.
- Explain settings in one plain sentence; no jargon.
- Private by default: no internet permission unless a feature truly needs
  it, then off by default and explained.
- No Google Play Services, Firebase, analytics or ads.

## Less on screen

The Newt look stays; the clutter goes. These follow ordinary Android layout, so
the apps feel familiar.

- **One main action per screen.** It gets the filled button, or a round
  floating button. Everything else is a plain icon in the top bar or an item in
  the ⋮ menu.
- **Top bar for getting around:** ← back, the screen's title, and at most two
  icon actions on the right. No boxed Back button.
- **Explain once.** A paragraph of help shows until the user acts on it or
  closes it. After that it is a one-line chip, or lives in Settings.
- **Say it once per group.** When rows in a list or chat repeat the same name,
  picture or time, show it once for the run.
- **Long-press and swipe are shortcuts, never the only way.** Every action they
  offer can also be reached by tapping something visible (for example on the
  detail screen), and is offered to the screen reader as an action.
- **Switches live in Settings**, not as buttons on the main screen.

## How the work is done

- Kotlin, Jetpack Compose and Material 3; built and released on GitHub
  Actions, no local Android setup needed.
- Every pull request runs: logic tests, screenshots in light, dark and 200%
  text, accessibility checks, lint, a permission allowlist check, a secret scan
  and, where it applies, an emulator test.
- Changes merge only after the owner says "merge it". Merges to `main`
  publish a signed release; installs and updates go through Obtainium.
- Updates to the owner are short, plain language, and say what to try on
  the phone.
