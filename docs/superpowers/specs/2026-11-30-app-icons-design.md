# Newt app icons you can tell apart when small

## Why

The owner has low vision. Every Newt icon was the same big newt with a small colored badge
in one corner, and three apps shared orange. At share-sheet size the badge is a few pixels
wide, so finding the right Newt app meant reading the label.

## Goals

- Each app can be told apart at share-sheet size by color and shape alone.
- Still clearly "one of mine": the newt stays in every icon.
- One place draws every icon, so they stay in step and new apps get it for free.

Non-goals: changing app names, the in-app look, or the newt drawing itself.

## Approaches considered

1. **Newt stays, symbol takes over** (picked). Variants mocked up: color tile with a small
   newt on top (A1), dark tile with a colored symbol (A2), color tile with a big symbol over a
   faint full-size newt (A3). The owner picked **A3**.
2. Drop the newt entirely: clearest, but loses "these are mine".
3. The newt acts out each app: charming, but fails at small sizes, which is the problem.

How it's built (owner agreed): one script, `scripts/make-icon.py` in the template, writes
each app's three icon files; run it once in each app, one PR per repo. Rejected: editing
each icon by hand (drifts), shipping icons in newt-android-lib (a release per icon change).

## Design

- Full circle of the app's own Tokyo Night color, never shared:
  Home cyan `#7DCFFF`, Phone green `#9ECE6A`, Messages teal `#73DACA`, Maps red `#F7768E`,
  Weather yellow `#E0AF68`, Reader purple `#BB9AF7`, Draw orange `#FF9E64`.
  Messages moved from orange to teal (not blue) because blue was too close to Home's cyan.
- A big dark (`#0B0C14`) symbol, the same symbols the badges used.
- The newt behind it, full size, as a solid color 22% of the way from the app color to dark
  (a blended color, not transparency, so overlapping legs don't show darker spots).
- A 1-unit rim of app color around the symbol, so the symbol always sits on the full app
  color; the script refuses any color under 7:1 against the symbol.
- Themed icons (monochrome): the symbol alone, larger. Newt Messages also uses this file as
  its notification icon, which becomes the speech bubble.
- The template's own placeholder: the solid newt on `#A9B1D6`.

## Left to the builder (calls made)

- Watermark strength 22% (mockup used 16%) so more of the newt survives at small sizes.
- Rim width, symbol size and placement, chosen by looking at the rendered previews.
