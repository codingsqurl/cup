# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users
One person: a friend called Cup Mr. (a.k.a. BazicShotz, beef_as_, Cup Mister). The squad sends him the link to get him into the dev@home Discord voice chat.

## Product Purpose
A one-page invite. Success means Cup Mr. hits **Join the voice chat**. Everything else on the page is flavor.

## Capabilities and Constraints
- Ships as a single `index.html` on GitHub Pages. The workflow copies only that file, plus `status.json`.
- `backend/StatusFetcher.java` writes `status.json` every 15 minutes with the server name, channel, online and member counts, invite URL and icon. The page has to work without it, falling back to the hardcoded invite link.
- The invite link opens Discord in a new tab.

## Brand Commitments
- Inside joke: 40+ Java one-liners asking Cup Mr. to join, e.g. `cupMr.join(voiceChat);`.
- Portugal green, red and gold.
- An espresso in a white porcelain demitasse with steam (inline SVG).
- The aliases line: BazicShotz · beef_as_ · Cup Mister.
- Look (requested 2026-11-28): the whole page is a VS Code session with tiled split panes, line numbers plus vim-style relative line numbers, and panes that reflow when the window is resized.

## Evidence on Hand
Live Discord counts come from `status.json`. There are no testimonials or other claims, and none should be invented.
