# SentinelAC

A lightweight, **server-side anti-cheat and administration suite** for
Minecraft **1.21.6** on the [Fabric](https://fabricmc.net/) mod loader.
Builds into a **single, self-contained `.jar`** (Fabric API is nested inside)
with no external dependencies to install.

> **Transparency:** SentinelAC contains no telemetry, no data collection, no
> obfuscation and no hidden network activity. The only optional outbound
> connection is a Discord webhook that *you* configure, disabled by default.
> See [docs/SECURITY.md](docs/SECURITY.md).

---

## Features

### Anti-cheat detections (16 checks)

| Category  | Checks |
|-----------|--------|
| Movement  | Speed, Fly, NoFall, Jesus (water walking), Step, Timer, Elytra exploits |
| Combat    | KillAura, Reach, AutoClicker, Criticals, Velocity (anti-knockback) |
| World     | Scaffold, FastBreak, InventoryMove |
| Packets   | BadPackets (packet-rate flood guard) |

Every check is:

- **Configurable** — thresholds, alert level, punish level, punishment type.
- **False-positive hardened** — buffers, violation decay, latency
  compensation, and structural exemptions (vehicles, elytra, riptide,
  knockback, slime blocks, teleports, ice, potions, join grace…).
- **Cheap** — O(online players) per tick, no threads, no reflection,
  no entity scans.

Suspicious behaviour is aggregated into a per-player *suspicion score*;
staff are notified when previously flagged players rejoin.

### Client observer mode (HUD)

Install the same jar on your **client** and you also get a local observer:
while you play on any server (or your own world), other players' visible
behaviour — impossible speed, hovering/flight, inhuman click rates — is
scored and shown on a toggleable HUD overlay (default key **H**), with
optional local chat alerts. Fully local, sends nothing, gives no gameplay
advantage. In singleplayer, the full server-side engine runs in your
integrated server and the world owner sees its alerts without enabling
cheats. Details and honest limitations: [docs/CLIENT.md](docs/CLIENT.md).

### Administration & quality of life

- **Alerts** — clickable staff alerts with ping, violation level and detail
  tooltips; per-staff mute toggle.
- **Automatic punishments** — none/kick/ban/custom command per check
  (all off by default; you opt in).
- **Clickable chat GUI** — `/anticheat` opens a click-to-run menu; works from
  vanilla clients, no client mod needed.
- **Moderation tools** — `/ac spectate`, staff mode, temporary exemptions,
  violation reset, per-player reports.
- **Player statistics** — kills, deaths, blocks, distance, playtime, peak
  suspicion; persisted across restarts.
- **Event logging** — JSONL files in `logs/sentinelac/`, rotated daily with
  configurable retention.
- **Chat improvements** — anti-spam rate limiting, duplicate suppression,
  staff chat (`/ac sc`).
- **Performance monitoring** — built-in TPS/MSPT tracker (`/ac tps`); checks
  self-silence during server lag to avoid false positives.
- **Optional Discord webhook** — alert/punishment notifications (opt-in).

---

## Quick start

### Requirements

- Java **21**
- Minecraft **1.21.6** server (or client, for singleplayer) with
  **Fabric Loader ≥ 0.16.0**

### Install

1. Build the jar (see below) or take `sentinelac-1.0.0.jar` from
   `build/libs/`.
2. Drop it into the server's `mods/` folder. **That's it** — Fabric API is
   bundled inside the jar.
3. Start the server. The default config is written to
   `config/sentinelac/config.json`.

### Build

```bash
./gradlew build          # Linux/macOS
gradlew.bat build        # Windows
```

The distributable jar appears at `build/libs/sentinelac-<version>.jar`
(ignore the `-sources` jar). The first build downloads Minecraft, mappings
and Fabric artifacts, so it needs an internet connection and a few minutes.
Full details and troubleshooting: [docs/BUILDING.md](docs/BUILDING.md).

---

## Documentation

| Document | Contents |
|----------|----------|
| [docs/BUILDING.md](docs/BUILDING.md) | Build instructions, toolchain versions, troubleshooting |
| [docs/CONFIGURATION.md](docs/CONFIGURATION.md) | Every config key explained |
| [docs/CHECKS.md](docs/CHECKS.md) | How each detection works, its options and exemptions |
| [docs/COMMANDS.md](docs/COMMANDS.md) | Command reference |
| [docs/SECURITY.md](docs/SECURITY.md) | Security & privacy statement |

## Project structure

```
├── build.gradle / settings.gradle / gradle.properties   Build config (Fabric Loom)
├── src/main/resources/
│   ├── fabric.mod.json            Mod metadata & entry point
│   └── sentinelac.mixins.json     Mixin registration
└── src/main/java/dev/sentinelac/
    ├── SentinelAC.java            Entry point; event wiring
    ├── config/                    Config model + loader (Gson)
    ├── core/                      Check base, per-player data, violations
    ├── checks/movement|combat|world/   The 16 detections
    ├── command/                   /anticheat command tree
    ├── chat/                      Anti-spam chat guard
    ├── stats/                     Player statistics
    ├── hooks/                     Static mixin→manager bridge
    ├── mixin/                     2 thin, fail-soft mixins
    └── util/                      Player/text helpers, TPS, logging, webhook
```

## License

MIT — see [LICENSE](LICENSE).
