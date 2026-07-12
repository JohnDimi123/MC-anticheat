package dev.sentinelac.checks.combat;

import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Detects fake criticals.
 *
 * <p>Critical hits require the attacker to be genuinely falling. "Criticals"
 * cheats fake this by claiming {@code onGround = false} (often with a
 * microscopic y-wiggle) while actually standing still. The signature is an
 * attack thrown while the client claims to be airborne, yet the server sees
 * solid ground under the player and essentially zero vertical motion across
 * recent ticks.</p>
 */
public final class CriticalsCheck extends Check {

    public CriticalsCheck() {
        super("Criticals", "combat",
                "Faking the airborne state to land critical hits from the ground",
                4, 0, "none");
        option("max-dy", 0.005);   // vertical motion below this is "not actually jumping"
        option("buffer", 3.0);
        option("buffer-decay", 0.5);
    }

    public void onAttack(ServerPlayerEntity player, PlayerData data, Entity target) {
        if (!isEnabled() || data.combatExempt(player) || player.isCreative()) {
            return;
        }
        if (data.liquidTicks > 0 || data.climbTicks > 0 || data.vehicleTicks > 0
                || data.ticksSinceTeleport < 20) {
            return;
        }

        boolean fakeAirborne = !data.claimedGround
                && data.hasGroundBelow
                && Math.abs(data.dy) < opt("max-dy")
                && Math.abs(data.lastDy) < opt("max-dy");

        if (fakeAirborne) {
            data.criticalsBuffer += 1.0;
            if (data.criticalsBuffer >= opt("buffer")) {
                flag(player, data, 2.0, "attacked while faking airborne state");
                data.criticalsBuffer = 0;
            }
        } else {
            data.criticalsBuffer = Math.max(0, data.criticalsBuffer - opt("buffer-decay"));
        }
    }
}
