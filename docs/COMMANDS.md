# Command Reference

Main command: **`/anticheat`** — alias **`/ac`**. Everything requires
`general.commandPermissionLevel` (default: 2, i.e. ops).

| Command | Description |
|---|---|
| `/ac` or `/ac gui` | Clickable chat menu with the common actions. |
| `/ac status` | Version of the truth: enabled checks, tracked players, TPS/MSPT. |
| `/ac tps` | Server TPS and milliseconds per tick. |
| `/ac reload` | Reload `config.json` without restarting. |
| `/ac alerts` | Toggle anti-cheat alerts for **yourself**. |
| `/ac player <player>` | Live report: ping, suspicion score, per-check VLs. |
| `/ac reset <player>` | Clear a player's violation levels. |
| `/ac exempt <player> <minutes>` | Temporarily exempt a player from all checks (1–1440 min). Logged. |
| `/ac unexempt <player>` | End an exemption early. |
| `/ac checks` | List all checks with click-to-toggle on/off buttons. |
| `/ac check <name>` | Details for one check (thresholds, punishment). |
| `/ac check <name> enable\|disable` | Toggle a check and save the config. |
| `/ac history [player]` | Last 10 violations (optionally for one player) from the in-memory ring; the full history is in `logs/sentinelac/`. |
| `/ac stats <player>` | Gameplay statistics — works for offline players by name. |
| `/ac staff` | Toggle staff mode: exempt from checks and receive alerts regardless of the alerts toggle. |
| `/ac spectate <player>` | Switch to spectator at the target's position (your game mode, position and dimension are remembered). |
| `/ac unspectate` | Return to where you were before spectating. |
| `/ac sc <message>` | Staff chat — visible only to alert-permission staff and staff-mode players. |

## Alert anatomy

```
[Sentinel] Steve failed KillAura VL 12.5 (32ms)
```

- Click the player name → runs `/ac player Steve`.
- Hover the check name → the violation detail (e.g. `hit 94.2° outside view`).
- `(32ms)` — the player's latency when they flagged, for judging lag.
