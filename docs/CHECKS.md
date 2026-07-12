# Detection Reference

How every check works, what can legitimately trigger similar behaviour (and
how that is excluded), and what each option means. All options live under
`checks.<name>.options` in the config.

**Shared design principles**

- *Buffers*: a single anomalous tick never flags. Evidence accumulates in a
  buffer that decays when behaviour is normal; only a full buffer flags.
- *Structural exemptions*: instead of guessing, states that legally break the
  rules (vehicles, elytra, riptide, knockback, slime bounces, pistons/
  explosions/wind charges via server-velocity detection, teleport & join
  grace, cobwebs/powder snow, creative/spectator/fly permission) simply turn
  the relevant checks off for a few ticks.
- *Latency fairness*: above `general.maxPingMs`, weights are halved and
  latency-sensitive checks skip; Reach and FastBreak additionally add
  per-ping allowances.
- *Lag fairness*: the Timer check silences itself while server MSPT is high.

---

## Movement

### Speed
Per-tick horizontal displacement vs. a dynamic cap built from context.
Vanilla sprint ≈ 0.28 b/t; sprint-jump bursts and ice momentum are allowed
via the air cap, a short post-liftoff bonus and an ice multiplier; Speed
potions scale the cap by the vanilla +20 %/level.
Options: `max-ground` (0.40), `max-air` (0.47), `ice-multiplier` (2.1),
`speed-effect-per-level` (0.2), `jump-boost-per-level` (0.05),
`buffer-limit` (3.0), `buffer-decay` (0.15).

### Fly
Two signals: **hover** (long airborne streaks with ~zero vertical motion,
impossible under gravity) and **ascend** (rising more than a jump allows
since leaving ground). Levitation, slow falling, bounces and server-side
upward pushes are exempt.
Options: `hover-min-air-ticks` (20), `hover-ticks` (15),
`max-jump-height` (1.35), `jump-boost-bonus` (0.75).

### NoFall
The actual NoFall mechanism is spoofing `onGround = true` in movement
packets. The check compares the claimed flag against the server's own
collision query below the player's box; sustained "on ground while mid-air"
is flagged. Standing on boats/shulkers counts as real ground.
Options: `min-air-ticks` (3), `buffer` (4), `buffer-decay` (0.25).

### Jesus
Walking on a collision-free fluid surface without touching the water.
Boats (vehicle exemption), Frost Walker (surface becomes frosted ice — not a
fluid), lily pads/waterlogged blocks (collision shape) and swimming
(touching water) are excluded structurally.
Options: `min-ticks` (8), `min-horiz-speed` (0.08).

### Step
Ground→ground transition with a Y jump above vanilla's 0.6-block step limit
(no airborne ticks in between = not a jump).
Options: `max-step` (0.9), `jump-boost-bonus` (0.4).

### Timer
Vanilla clients send exactly 20 movement packets per real-time second; Timer
cheats scale that up. Packets are counted against the wall clock over a
rolling window and several consecutive over-rate windows are required.
Disabled while the server itself lags.
Options: `max-packets-per-second` (22), `consecutive-windows` (3),
`window-seconds` (3), `max-mspt` (60).

### Elytra
While gliding: speed above physical limits without a recent firework/riptide
boost, and sustained net climbing without any boost source.
Options: `max-speed` (2.6 b/t), `boost-grace-ticks` (80),
`max-unboosted-rise` (18).

---

## Combat

### Reach
Eye-to-hitbox distance at attack time vs. the attack-range attribute, with a
flat tolerance, hitbox expansion for client interpolation, a victim-speed
term and a per-100 ms-ping allowance. Requires repeated over-reach (buffer).
Options: `tolerance` (0.30), `hitbox-expansion` (0.35),
`latency-per-100ms` (0.12), `victim-speed-factor` (3.0), `buffer` (2),
`buffer-decay` (0.25).

### KillAura
Independent signals: hits landed far outside the attacker's view cone
(vanilla needs the crosshair on the target), attacking several distinct
entities within a short window (aura sweep), and impossible attack states
(attacking while sleeping or while using an item).
Options: `max-angle` (80°), `min-angle-distance` (1.5),
`switch-window-ticks` (12), `max-targets` (3).

### AutoClicker
From arm-swing cadence: burst CPS over a hard cap, high CPS sustained for
many seconds, and robotic interval consistency (standard deviation of click
gaps far below human jitter). Mining swings are excluded (vanilla mining
swings once per tick).
Options: `max-cps` (20), `sustained-cps` (13), `sustained-seconds` (8),
`consistency-sample` (20), `consistency-min-cps` (8),
`consistency-max-std-ms` (5), `flag-cooldown-ms` (3000).

### Criticals
Fake-crit cheats claim to be airborne (for the crit condition) while
actually standing still. Flagged when attacks are thrown with
`onGround=false` claimed, solid ground verified below, and no real vertical
motion across recent ticks.
Options: `max-dy` (0.005), `buffer` (3), `buffer-decay` (0.5).

### Velocity
When the server applies knockback (read *after* knockback resistance, so
netherite is handled), the client must move. The peak horizontal speed over
the next few ticks is compared with the applied push; wall collisions,
water, ladders, cobwebs and follow-up knockback abort the measurement.
Repeated under-response flags.
Options: `min-expected` (0.15), `sample-ticks` (5), `min-response` (0.30),
`buffer` (3).

---

## World / interaction

### Scaffold
Heuristic bridging tells: blocks placed beneath the player while moving
(especially away from the placement) with a near-horizontal camera — humans
bridge looking well down — plus an abnormal below-feet placement rate.
Low weights + buffer, so evidence must accumulate.
Options: `min-pitch` (40°), `min-move-speed` (0.12),
`max-places-per-second` (6), `buffer` (3), `buffer-decay` (0.25).

### FastBreak
Measures actual digging time (attack-block start → break) against the
expected time computed by the game's own `calcBlockBreakingDelta` — which
already accounts for tools, enchantments, Haste/Fatigue, water and being
airborne — with a ping allowance. Optionally cancels too-fast breaks.
Options: `tolerance` (0.65), `min-expected-ticks` (4), `buffer` (3),
`buffer-decay` (0.5), `cancel-break` (0 = off, 1 = on).

### InventoryMove
A vanilla client releases movement keys when a screen opens and cannot
sprint with one open; momentum dies within a few ticks. Repeated slot clicks
while sprinting or while sustaining walking speed are machine-assisted.
Options: `min-speed` (0.15), `min-clicks` (4), `window-ms` (3000).

### BadPackets
Raw rate caps on movement, swing and inventory packets — far above anything
a vanilla client can produce. Doubles as a flood/DoS guard, hence the
default kick at `punishVl` 25. Per-player flag cooldown prevents alert storms.
Options: `max-move-packets-per-second` (50), `max-swings-per-second` (30),
`max-clicks-per-second` (25), `flag-cooldown-ticks` (40).

---

## Known limitations (honesty section)

- **Server-side only**: rotations and clicks are client-authoritative;
  "silent"/"legit" cheat modes tuned to stay within human envelopes cannot
  be proven from the server. SentinelAC aims to catch everything blatant and
  to make subtle cheating no better than legit play, which is the realistic
  goal for any server-side anti-cheat.
- **Scaffold/InventoryMove are heuristics** — keep their punishments off and
  treat their alerts as investigation hints (use `/ac spectate`).
- Extreme TPS collapse degrades movement data quality; most checks
  self-silence, trading detection for zero false positives.
