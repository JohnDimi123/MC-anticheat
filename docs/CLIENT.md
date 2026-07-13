# Client Observer Mode

Install the same jar in your **client's** `mods/` folder and SentinelAC adds a
local "observer mode": while you play — on any server, or in your own worlds —
it watches the *other* players around you and surfaces suspicious behaviour on
a HUD overlay.

## What you see

- **Floating labels** above every visible player: their username plus a live
  verdict — green `not hacking`, yellow `suspicious (3.2)` while a score is
  climbing, or bold red `HACKING (7.5) · Fly: hovering 24 ticks` past the
  alert threshold. Rendered like vanilla nametags (camera-facing,
  full-bright), up to `client.nametagRange` blocks away. Players only exist
  on your client within render distance, so labels cover the players you can
  see.
- **HUD panel** (top-right): the most suspicious nearby players with a
  suspicion score and the last reason
  (`Steve  7.5  Fly: hovering 24 ticks`). Toggle it with **H**
  (rebindable in Options → Controls → Key Binds).
- **Local chat alerts** when someone's score crosses `client.alertSuspicion`.
- Scores decay over time, so old flags fade out (red labels turn back green
  once the score drops below the threshold).

Everything is local. The observer reads only what the server already sends to
your client and transmits nothing — other players and the server cannot tell
it is running.

## What it can (and can't) detect

Your client only receives interpolated positions, poses and swing animations
for other players — far less than a server sees. Observer mode therefore
covers the *visually blatant* cheats:

| Check | Signal |
|---|---|
| Speed | Rolling-average movement beyond Speed II + sprint-jumping |
| Fly | Hovering mid-air, or climbing far beyond jump height |
| FastClicks | Arm-swing rate beyond human clicking (mining is excluded via a crosshair raycast) |

Elytra, riptide, boats, water, ladders, creative and spectator (from the tab
list) are excluded automatically. Pearls and teleports grant a grace window.

**Treat scores as leads, not verdicts.** Other players' potion effects are
invisible to your client, so thresholds are deliberately generous; a high
score means "watch this player", not "ban this player". Subtle cheats
(reach, killaura within human envelopes) cannot be proven from another
client's viewpoint — no client-side tool can.

## Your own worlds

In singleplayer and LAN worlds your game *is* the server, so the full 16-check
server-side engine runs too — and as the world owner you receive its alerts
and can use `/anticheat` without enabling cheats. The observer HUD works
there as well.

## Configuration

The `client` block in `config/sentinelac/config.json`:

| Key | Default | Meaning |
|---|---|---|
| `observerEnabled` | `true` | Master switch for observing other players. |
| `hudEnabled` | `true` | Show the HUD panel (plus the H toggle in game). |
| `chatAlerts` | `true` | Local chat message on high suspicion. |
| `hudMaxEntries` | `8` | Max players listed on the HUD. |
| `nametagsEnabled` | `true` | Floating hacking/not-hacking labels above players. |
| `nametagRange` | `48.0` | Max distance (blocks) at which labels render. |
| `alertSuspicion` | `6.0` | Score at which chat alerts fire. |
| `suspicionDecayPerSecond` | `0.15` | How fast scores fade. |
| `maxAverageSpeed` | `0.62` | Blocks/tick rolling average considered impossible. |
| `maxRise` | `8.0` | Blocks risen since leaving ground considered impossible. |
| `hoverMinAirTicks` / `hoverTicks` | `25` / `20` | Hover detection windows. |
| `maxSwingsPerSecond` | `16.0` | Swing rate flagged as clicker. |

## A note on server rules

Observer mode gives no gameplay advantage and changes nothing about how you
play, but every server sets its own rules about client modifications — if a
server's rules are strict about mods, check with its staff first.
