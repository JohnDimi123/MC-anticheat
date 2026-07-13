package dev.sentinelac.core;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.config.CheckConfig;
import dev.sentinelac.config.SentinelConfig;
import dev.sentinelac.util.PlayerUtil;
import dev.sentinelac.util.TextUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Central sink for violations: accumulates VLs, broadcasts staff alerts,
 * executes configured punishments, decays VLs over time, and keeps a short
 * in-memory history for {@code /anticheat history}.
 */
public final class ViolationManager {

    private static final int HISTORY_SIZE = 200;

    /** Staff who used {@code /anticheat alerts} to mute their alerts. */
    private final Set<UUID> alertsMuted = new HashSet<>();
    private final ArrayDeque<Violation> history = new ArrayDeque<>();

    /**
     * Records a violation from a check. All alert/punish policy lives here so
     * individual checks stay small.
     */
    public void flag(Check check, ServerPlayerEntity player, PlayerData data, double weight, String detail) {
        SentinelAC ac = SentinelAC.get();
        SentinelConfig config = ac.config();
        CheckConfig cc = check.config();

        // Laggy players get the benefit of the doubt: halve the weight.
        int ping = PlayerUtil.ping(player);
        if (ping > config.general.maxPingMs) {
            weight *= 0.5;
        }
        if (weight <= 0) {
            return;
        }

        double vl = data.violations.merge(check.getName(), weight, Double::sum);

        Violation violation = new Violation(System.currentTimeMillis(), data.name, check.getName(), vl, detail);
        synchronized (history) {
            history.addLast(violation);
            if (history.size() > HISTORY_SIZE) {
                history.pollFirst();
            }
        }
        ac.eventLogger().log("violation", data.name, check.getName(), vl, detail);

        // Update the lifetime peak suspicion statistic.
        ac.stats().recordSuspicion(player, data.totalViolations());

        if (vl >= cc.alertVl) {
            maybeAlert(player, data, check, vl, detail, ping);
        }
        if (cc.punishVl > 0 && vl >= cc.punishVl && !"none".equalsIgnoreCase(cc.punishment)) {
            punish(player, data, check, vl);
        }
    }

    private void maybeAlert(ServerPlayerEntity player, PlayerData data, Check check,
                            double vl, String detail, int ping) {
        SentinelAC ac = SentinelAC.get();
        long now = System.currentTimeMillis();
        long cooldownMs = ac.config().general.alertCooldownSeconds * 1000L;
        Long last = data.lastAlertMs.get(check.getName());
        if (last != null && now - last < cooldownMs) {
            return;
        }
        data.lastAlertMs.put(check.getName(), now);

        String vlStr = String.format(Locale.ROOT, "%.1f", vl);
        MutableText message = TextUtil.prefix()
                .append(TextUtil.clickable(data.name, Formatting.RED,
                        "/anticheat player " + data.name,
                        "Click to inspect " + data.name))
                .append(Text.literal(" failed ").formatted(Formatting.GRAY))
                .append(TextUtil.hoverable(check.getName(), Formatting.YELLOW, detail == null ? check.getDescription() : detail))
                .append(Text.literal(" VL " + vlStr).formatted(Formatting.GOLD))
                .append(Text.literal(" (" + ping + "ms)").formatted(Formatting.DARK_GRAY));

        broadcastToStaff(ac.server(), message, true);
        SentinelAC.LOGGER.info("[ALERT] {} failed {} (VL {}) {}", data.name, check.getName(), vlStr, detail);
        if (ac.config().webhook.sendAlerts) {
            ac.webhook().send(ac.config().webhook,
                    "**" + data.name + "** failed **" + check.getName() + "** VL " + vlStr
                            + (detail != null ? " — " + detail : ""));
        }
    }

    /** Executes the configured punishment and resets the check's VL. */
    private void punish(ServerPlayerEntity player, PlayerData data, Check check, double vl) {
        SentinelAC ac = SentinelAC.get();
        CheckConfig cc = check.config();
        String vlStr = String.format(Locale.ROOT, "%.1f", vl);
        data.violations.put(check.getName(), 0.0);

        String action = cc.punishment.toLowerCase(Locale.ROOT);
        MinecraftServer server = ac.server();
        switch (action) {
            case "kick" -> player.networkHandler.disconnect(
                    Text.literal("Kicked by SentinelAC: unfair advantage detected (" + check.getName() + ")"));
            case "ban" -> runConsoleCommand(server,
                    "ban " + data.name + " SentinelAC: " + check.getName() + " (VL " + vlStr + ")");
            case "command" -> {
                if (!cc.punishCommand.isBlank()) {
                    runConsoleCommand(server, cc.punishCommand
                            .replace("%player%", data.name)
                            .replace("%check%", check.getName())
                            .replace("%vl%", vlStr));
                }
            }
            default -> {
                return; // "none" or unknown — nothing to do
            }
        }

        ac.eventLogger().log("punishment", data.name, check.getName(), vl, action);
        SentinelAC.LOGGER.warn("[PUNISH] {} -> {} for {} (VL {})", data.name, action, check.getName(), vlStr);
        broadcastToStaff(server, TextUtil.prefix()
                .append(Text.literal(data.name).formatted(Formatting.RED))
                .append(Text.literal(" was punished (" + action + ") for ").formatted(Formatting.GRAY))
                .append(Text.literal(check.getName()).formatted(Formatting.YELLOW))
                .append(Text.literal(" VL " + vlStr).formatted(Formatting.GOLD)), false);
        if (ac.config().webhook.sendPunishments) {
            ac.webhook().send(ac.config().webhook,
                    ":hammer: **" + data.name + "** punished (**" + action + "**) for **"
                            + check.getName() + "** VL " + vlStr);
        }
    }

    private void runConsoleCommand(MinecraftServer server, String command) {
        try {
            server.getCommandManager().executeWithPrefix(server.getCommandSource(), command);
        } catch (Exception e) {
            SentinelAC.LOGGER.error("Failed to run punishment command: {}", command, e);
        }
    }

    /**
     * Sends a message to every online staff member (permission-gated), plus
     * players in staff mode. Honors per-staff alert muting when
     * {@code respectMute} is set.
     */
    public void broadcastToStaff(MinecraftServer server, Text message, boolean respectMute) {
        if (server == null) {
            return;
        }
        SentinelAC ac = SentinelAC.get();
        int level = ac.config().general.alertPermissionLevel;
        for (ServerPlayerEntity staff : server.getPlayerManager().getPlayerList()) {
            PlayerData staffData = ac.players().get(staff);
            // The singleplayer/LAN world owner always counts as staff, so
            // alerts are visible without needing to enable cheats.
            boolean privileged = staff.hasPermissionLevel(level)
                    || staffData.staffMode
                    || server.isHost(staff.getGameProfile());
            if (!privileged) {
                continue;
            }
            if (respectMute && alertsMuted.contains(staff.getUuid())) {
                continue;
            }
            staff.sendMessage(message, false);
        }
    }

    /** Toggles alert visibility for one staff member. @return true if now enabled. */
    public boolean toggleAlerts(UUID uuid) {
        if (alertsMuted.remove(uuid)) {
            return true;
        }
        alertsMuted.add(uuid);
        return false;
    }

    /** Applies the once-per-minute violation decay. Called from the tick loop. */
    public void tickDecay(long tick) {
        if (tick % 1200 != 0) {
            return;
        }
        double decay = SentinelAC.get().config().general.violationDecayPerMinute;
        if (decay <= 0) {
            return;
        }
        for (PlayerData data : SentinelAC.get().players().all()) {
            data.violations.replaceAll((check, vl) -> Math.max(0.0, vl - decay));
            data.violations.values().removeIf(vl -> vl <= 0.0);
        }
    }

    /** Most recent violations, newest last. Optionally filtered by player name. */
    public List<Violation> recentHistory(String playerFilter, int limit) {
        List<Violation> result = new ArrayList<>();
        synchronized (history) {
            var it = history.descendingIterator();
            while (it.hasNext() && result.size() < limit) {
                Violation v = it.next();
                if (playerFilter == null || v.player().equalsIgnoreCase(playerFilter)) {
                    result.add(v);
                }
            }
        }
        return result;
    }
}
