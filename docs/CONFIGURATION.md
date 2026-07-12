# Configuration Guide

Everything lives in **`config/sentinelac/config.json`**, created with safe
defaults on first launch. Apply changes with `/anticheat reload` — no restart
needed. Missing keys are re-added with defaults on the next save, so the file
is always complete and self-documenting.

## `general`

| Key | Default | Meaning |
|---|---|---|
| `commandPermissionLevel` | `2` | Vanilla permission level required for `/anticheat` (2 = ops). |
| `alertPermissionLevel` | `2` | Permission level that receives alerts. |
| `alertCooldownSeconds` | `3` | Minimum gap between alerts for the same player+check. |
| `maxPingMs` | `400` | Above this latency, violation weights are halved and latency-sensitive checks (e.g. Reach) skip. |
| `violationDecayPerMinute` | `2.0` | VL subtracted from every check each minute, so honest one-off flags fade away. |
| `logViolationsToFile` | `true` | Write the JSONL event log. |
| `logRetentionDays` | `14` | Event log files older than this are deleted at startup. |
| `joinNotifyMinSuspicion` | `25.0` | Staff are notified when a player whose lifetime peak suspicion exceeds this joins. |
| `joinGraceTicks` | `100` | Silence after join (chunk loading causes odd movement). |
| `teleportGraceTicks` | `40` | Silence after teleports/portals/pearls. |

## `chat`

| Key | Default | Meaning |
|---|---|---|
| `antiSpamEnabled` | `true` | Master switch for the chat limiter. |
| `minMessageIntervalMs` | `750` | Minimum delay between messages per player. |
| `blockDuplicateMessages` | `true` | Drop a message identical to the sender's previous one… |
| `duplicateWindowSeconds` | `10` | …within this window. |

Staff (players with `alertPermissionLevel`) are never rate-limited.

## `webhook` (optional, off by default)

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `false` | Master switch. |
| `url` | `""` | Your Discord webhook URL. Must start with `https://discord.com/api/webhooks/`. |
| `sendAlerts` | `true` | Forward staff alerts. |
| `sendPunishments` | `true` | Forward automatic punishments. |
| `minIntervalMs` | `2000` | Rate limit; excess messages are dropped. |

## `checks.<name>`

Every check has the same shape:

```json
"speed": {
  "enabled": true,
  "alertVl": 5.0,
  "punishVl": 0.0,
  "punishment": "none",
  "punishCommand": "",
  "options": { "max-ground": 0.4, "...": 0 }
}
```

| Key | Meaning |
|---|---|
| `enabled` | Turn the check on/off (also togglable in game: `/ac check <name> enable\|disable`). |
| `alertVl` | Violation level at which staff alerts begin. |
| `punishVl` | Violation level that triggers the punishment. `0` = never punish automatically. |
| `punishment` | `none`, `kick`, `ban`, or `command`. |
| `punishCommand` | Console command template for `punishment = "command"`. Placeholders: `%player%`, `%check%`, `%vl%`. Example: `"tempban %player% 1h Cheating: %check% (VL %vl%)"`. |
| `options` | Check-specific numeric knobs — all documented in [CHECKS.md](CHECKS.md). |

### Recommended punishment rollout

1. Run with defaults (alerts only) for a few days and watch `/ac history`.
2. Raise `alertVl` for anything noisy in your environment.
3. Only then set `punishVl` (a good rule of thumb: 4–8× the `alertVl`) —
   starting with `kick`, which a false positive survives easily.

`BadPackets` is the exception: it ships with `punishVl: 25, punishment: "kick"`
because packet flooding threatens server health and has no legitimate cause.

## Violation levels in one paragraph

Each detection adds a *weight* (usually 1–5) to the player's VL for that
check. VLs decay by `violationDecayPerMinute`. Alerts fire above `alertVl`
(with the cooldown), punishment fires above `punishVl` and resets the VL.
The sum of all a player's VLs is their *suspicion score*, shown in
`/ac player` and recorded as a lifetime peak in the statistics.
