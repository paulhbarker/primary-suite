# Block Stacker admin

> Status: **B3 done** (checked on the phone against the Pi). The admin now matches the rebuilt web admin (simple-games `fc08884`).

## Goal

Run the Block Stacker admin from the app with the same controls as the web admin (`/block-stacker/admin`, `frontend/src/games/block-stacker/admin/Admin.tsx` and `ThemeCard.tsx`). The game runs on the display; the server stores the settings and the stats and forwards button presses.

## Decisions

| Topic | Decision |
|---|---|
| Scope | Everything in the web admin: Game on, Press the button, difficulty presets and custom values with the speed chart, the theme picker and the background / blocks mix, the stats and Reset stats. |
| Order | One column of cards, at most 560 dp wide: Game, Difficulty, Theme, Stats. Game comes first (the web has it in the second column) because it's what the host reaches for mid-game. |
| What sends at once | As on the web: a difficulty preset, the theme, the background, the blocks and Game on. Each sends the whole settings object from the server's last state with the one change. |
| Custom difficulty | Typing in any field (or tapping Custom) starts a draft. **Apply custom** sends it with `preset: "custom"`, **Cancel** drops it. A broadcast from elsewhere doesn't overwrite a draft. |
| Inputs | Text fields, as on the web: width and snap in percent, speeds in field widths per second. The web clamps values while typing; here an out-of-range value is flagged ("From 5 to 20") and Apply waits. Limits copied from `LIMITS` in `types.ts`. |
| Themes | The display owns the themes and the server only stores ids, so the ids and names are copied into `BlockStackerLooks.kt`. A new theme on the web needs adding there too. "Custom" appears in the preset picker only when the look is mixed by hand. |
| Presets | The server sends them (names, descriptions, values), so they aren't copied. |
| Press the button | Fires on touch, like the arcade buttons. Disabled while Game on is off (the server would drop it). |
| Reset stats | Asks first, as the web's `confirm()` does. Disabled with no games played. |
| Connect | The server sends the full state unasked. The app never sends `block-stacker-get-state`. |
| Offline | Sending controls are disabled and the Offline badge shows. Custom values can still be typed. Failed sends show "Not connected to the game server." |
| Dropped | The old status line, How to play and the message log: the web admin no longer has them. |

## Protocol (from `backend/cmd/block_stacker.go`)

| Direction | Type | Payload |
|---|---|---|
| in | `block-stacker-game-state` | `{settings: {rows, startSpeed, endSpeed, speedCurve, startWidth, perfectTolerance, preset, gameEnabled, theme, background, blocks}, presets: [{id, name, description, difficulty}], state: {totalGamesPlayed, gamesWon, highScore, lastUpdated}}` |
| in | `button-press` | `{id: 1}`, forwarded to every client; ignored |
| out | `block-stacker-update-settings` | the full settings. The server merges, normalizes, saves and broadcasts. |
| out | `block-stacker-reset-stats` | `{}` |
| out | `button-press` | `{id: 1}` |

The display sends `block-stacker-result`; the admin never does.

## Code

- `BlockStackerProtocol.kt`: difficulty (with `speedForRow`), settings, presets, stats, full state, limits, commands.
- `BlockStackerLooks.kt`: themes, backgrounds and block styles copied from the display, and `resolve` (the web's `resolveLook`).
- `DifficultyForm.kt`: the custom fields as text, with validation.
- `BlockStackerViewModel.kt`, `BlockStackerScreen.kt`, `res/values/strings_blockstacker.xml`.

## Phases

### B1, B2: first admin (2026-10-17)
- [x] Max levels / speeds admin, checked against the Pi

### B3: the rebuilt game
- [x] Protocol, looks and form, with tests
- [x] View model, with tests (follow broadcasts, keep a draft, presets, apply, cancel, themes, Game on, press, reset stats, failures, offline)
- [x] Screen, with Robolectric tests
- [x] On the phone against the Pi: Hard and a custom value reached the server, a theme picked on the phone reached the server, and a change sent from elsewhere showed in the app

## Progress log

| Date | Phase | Notes |
|---|---|---|
| 2026-10-17 | B1 | Built the admin screen. 28 tests. |
| 2026-10-17 | B2 | On the Galaxy S10+ against the Pi: Save and Test button press worked. |
| 2026-12-07 | B3 | Rebuilt for the new game: difficulty presets and custom values, speed chart, themes, stats. 33 tests in the package, 565 in the suite. Checked on the Galaxy S10+ against the Pi, then put the Pi back on Medium and the default theme. |
| 2026-12-07 | B3 | The server shifted its presets up a level (Easy is the old Medium, Medium the old Hard, Hard tops out at 4). The app reads presets from the server, so only the fallback default and test fixtures changed. Checked Hard on the phone. |
