package dev.sentinelac.checks.world;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import net.minecraft.item.BlockItem;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.Locale;

/**
 * Detects Scaffold cheats (automatic bridging).
 *
 * <p>Server-side scaffold detection is heuristic by nature — rotations are
 * client-authoritative — so this check looks for the classic tells and keeps
 * weights low, letting the buffer and VL system aggregate evidence:</p>
 * <ul>
 *   <li>Placing blocks beneath oneself while moving away from the placement
 *       and looking near-horizontal (legit bridging requires looking well
 *       down; god-bridgers look down ~75°).</li>
 *   <li>Sustained below-feet placement faster than humans bridge.</li>
 * </ul>
 */
public final class ScaffoldCheck extends Check {

    public ScaffoldCheck() {
        super("Scaffold", "world",
                "Automated bridging: placing blocks below while looking away",
                5, 0, "none");
        option("min-pitch", 40.0);          // flag placements below feet with pitch under this
        option("min-move-speed", 0.12);
        option("max-places-per-second", 6.0);
        option("buffer", 3.0);
        option("buffer-decay", 0.25);
    }

    /** Called for every block-use that may place a block, on the main thread. */
    public void onPlaceBlock(ServerPlayerEntity player, PlayerData data, Hand hand, BlockHitResult hit) {
        if (!isEnabled() || data.combatExempt(player) || player.isCreative()) {
            return;
        }
        if (!(player.getStackInHand(hand).getItem() instanceof BlockItem)) {
            return;
        }

        BlockPos placed = hit.getBlockPos().offset(hit.getSide());
        boolean belowFeet = placed.getY() < MathHelper.floor(player.getY())
                && Math.abs(placed.getX() + 0.5 - player.getX()) < 1.6
                && Math.abs(placed.getZ() + 0.5 - player.getZ()) < 1.6;
        if (!belowFeet) {
            return;
        }

        float pitch = player.getPitch();
        double suspicion = 0;
        String detail = null;

        // Bridging while barely looking down.
        if (data.horizSpeed > opt("min-move-speed") && pitch < opt("min-pitch")) {
            // Moving away from the block being placed makes it worse.
            double moveDot = 0;
            if (data.horizSpeed > 1e-4) {
                double lookX = -MathHelper.sin((float) Math.toRadians(player.getYaw()));
                double lookZ = MathHelper.cos((float) Math.toRadians(player.getYaw()));
                moveDot = (data.dx * lookX + data.dz * lookZ) / data.horizSpeed;
            }
            suspicion = moveDot < -0.3 ? 1.5 : 1.0;
            detail = String.format(Locale.ROOT,
                    "bridged below feet at pitch %.0f° (speed %.2f)", pitch, data.horizSpeed);
        }

        // Placement rate below feet.
        long now = System.currentTimeMillis();
        data.placeTimes.addLast(now);
        int recentPlaces = PlayerData.countRecent(data.placeTimes, now, 1000);
        if (recentPlaces > opt("max-places-per-second")) {
            suspicion += 0.5;
            if (detail == null) {
                detail = recentPlaces + " below-feet placements in 1s";
            }
        }

        if (suspicion > 0) {
            data.scaffoldBuffer += suspicion;
            if (data.scaffoldBuffer >= opt("buffer")) {
                flag(player, data, 2.0, detail);
                data.scaffoldBuffer = 0;
            }
        } else {
            data.scaffoldBuffer = Math.max(0, data.scaffoldBuffer - opt("buffer-decay"));
        }
    }
}
