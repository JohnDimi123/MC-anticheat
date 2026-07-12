# Security & Privacy Statement

SentinelAC is designed to be fully auditable. This document states exactly
what the mod does and does not do, and where to verify each claim.

## What the mod does NOT do

- **No telemetry / analytics** — there is no code that phones home, counts
  installs, or reports usage.
- **No data collection or transmission** — player statistics and event logs
  are written only to the server's own disk (`config/sentinelac/`,
  `logs/sentinelac/`). Nothing leaves the machine.
- **No cryptocurrency mining, no malware, no backdoors** — the mod registers
  no background threads besides the JVM-managed async executor used by the
  optional webhook.
- **No obfuscation** — the published artifact is built directly from this
  source with standard Fabric tooling; class and method names are unchanged.
- **No hidden network connections** — see below for the single, opt-in
  exception.

## The one network feature (opt-in)

`util/WebhookNotifier.java` implements optional Discord webhook alerts:

- **Disabled by default** (`webhook.enabled = false`).
- Sends only the alert text the server owner already sees in chat/console.
- Refuses any URL that does not start with
  `https://discord.com/api/webhooks/` (or `discordapp.com`), so it cannot be
  redirected to an arbitrary host by a config edit.
- Rate-limited and fire-and-forget; failures are logged and dropped.

Grep the entire codebase for `HttpClient`, `Socket`, or `URL` — this class is
the only match.

## Permissions & external code

- **Dependencies:** Fabric Loader and Fabric API only (both open source,
  standard for every Fabric mod). Gson and SLF4J are used from Minecraft's
  own bundled libraries — the mod adds no third-party libraries of its own.
- **Mixins:** exactly two, both read-only observers
  (`ServerPlayNetworkHandlerMixin` counts packet arrivals;
  `LivingEntityMixin` observes knockback application). Neither modifies
  vanilla behaviour, and both are `require = 0` (fail-soft).
- **Commands:** everything under `/anticheat` is gated by vanilla permission
  level (default 2 = ops). Punishments run through the normal server command
  manager with server-console permissions and are fully visible in the log.

## Data stored on disk

| File | Contents | Purpose |
|------|----------|---------|
| `config/sentinelac/config.json` | Settings | Configuration |
| `config/sentinelac/stats.json` | Per-UUID gameplay counters (kills, playtime, …) | `/ac stats`, join notices |
| `logs/sentinelac/sentinel-YYYY-MM-DD.jsonl` | Violations, punishments, joins/leaves, blocked chat | Audit trail; auto-pruned after `logRetentionDays` |

Delete these files at any time; the mod recreates what it needs.

## Reporting

If you believe you've found a security issue, open an issue on the source
repository.
