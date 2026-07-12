package dev.sentinelac.checks.world;

import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects InventoryMove cheats: interacting with inventory slots while
 * moving at full speed.
 *
 * <p>A vanilla client releases all movement keys the moment a screen opens,
 * so momentum decays within a few ticks. Sprinting is impossible with a
 * screen open at all. Repeated slot clicks while sprinting or while
 * horizontal speed stays at walking pace are therefore machine-assisted.
 * Several suspicious clicks inside a window are required, which forgives the
 * legitimate click-right-after-opening case.</p>
 */
public final class InventoryMoveCheck extends Check {

    public InventoryMoveCheck() {
        super("InventoryMove", "world",
                "Clicking inventory slots while running at full speed",
                4, 0, "none");
        option("min-speed", 0.15);      // sustained blocks/tick that counts as "moving"
        option("min-clicks", 4);        // suspicious clicks in the window before flagging
        option("window-ms", 3000);
    }

    /** Called for every click-slot packet, on the main thread. */
    public void onClickSlot(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || data.combatExempt(player) || player.isCreative()
                || data.vehicleTicks > 0 || data.glideTicks > 0) {
            return;
        }

        // Sustained movement across the last two ticks, or active sprint flag.
        boolean moving = Math.min(data.horizSpeed, data.lastHorizSpeed) > opt("min-speed")
                && data.groundTicks > 2;
        boolean suspicious = player.isSprinting() || moving;
        if (!suspicious) {
            return;
        }

        long now = System.currentTimeMillis();
        data.suspiciousClickTimes.addLast(now);
        int count = PlayerData.countRecent(data.suspiciousClickTimes, now, (long) opt("window-ms"));
        if (count >= opt("min-clicks")) {
            flag(player, data, 2.0, String.format(Locale.ROOT,
                    "%d inventory clicks while moving at %.2f b/t", count, data.horizSpeed));
            data.suspiciousClickTimes.clear();
        }
    }
}
