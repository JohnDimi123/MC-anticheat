package dev.sentinelac.checks.world;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Detects raw packet-rate abuse: clients flooding movement, swing or
 * inventory packets far beyond anything vanilla produces. This is both a
 * cheat signature (packet-based exploits, lag machines) and a denial-of-
 * service guard, so its default punishment is a kick.
 *
 * <p>Flags carry a per-player cooldown so a flooding bot generates one alert
 * per window instead of thousands.</p>
 */
public final class BadPacketsCheck extends Check {

    public BadPacketsCheck() {
        super("BadPackets", "packets",
                "Flooding the server with impossible packet rates",
                5, 25, "kick");
        option("max-move-packets-per-second", 50);
        option("max-swings-per-second", 30);
        option("max-clicks-per-second", 25);
        option("flag-cooldown-ticks", 40);
    }

    private boolean onCooldown(PlayerData data) {
        return data.currentTick - data.lastBadPacketFlagTick < opt("flag-cooldown-ticks");
    }

    private boolean exempt(ServerPlayerEntity player, PlayerData data) {
        return !isEnabled()
                || data.ticksSinceJoin < SentinelAC.get().config().general.joinGraceTicks
                || data.combatExempt(player);
    }

    public void onMovePacket(ServerPlayerEntity player, PlayerData data) {
        if (exempt(player, data) || onCooldown(data)) {
            return;
        }
        int count = PlayerData.countRecent(data.movePacketTimes, System.currentTimeMillis(), 1000);
        if (count > opt("max-move-packets-per-second")) {
            data.lastBadPacketFlagTick = data.currentTick;
            flag(player, data, 5.0, count + " movement packets in 1s");
        }
    }

    public void onSwing(ServerPlayerEntity player, PlayerData data) {
        if (exempt(player, data) || onCooldown(data)) {
            return;
        }
        int count = PlayerData.countRecent(data.swingTimes, System.currentTimeMillis(), 1000);
        if (count > opt("max-swings-per-second")) {
            data.lastBadPacketFlagTick = data.currentTick;
            flag(player, data, 5.0, count + " swing packets in 1s");
        }
    }

    public void onClickSlot(ServerPlayerEntity player, PlayerData data) {
        if (exempt(player, data) || onCooldown(data)) {
            return;
        }
        int count = PlayerData.countRecent(data.clickTimes, System.currentTimeMillis(), 1000);
        if (count > opt("max-clicks-per-second")) {
            data.lastBadPacketFlagTick = data.currentTick;
            flag(player, data, 5.0, count + " inventory clicks in 1s");
        }
    }
}
