package dev.sentinelac.checks.combat;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects Velocity / Anti-Knockback cheats.
 *
 * <p>When the server applies knockback it sets the player's velocity and the
 * client is obliged to act on it. We record the expected horizontal push at
 * the moment knockback is applied (post knockback-resistance, so netherite
 * armor is accounted for automatically), then watch the next few ticks of
 * actual movement. A player who repeatedly moves far less than the applied
 * push — with wall collisions, water, ladders and follow-up knockback all
 * excluded — is cancelling knockback client-side.</p>
 */
public final class VelocityCheck extends Check {

    public VelocityCheck() {
        super("Velocity", "combat",
                "Ignoring or reducing server-applied knockback",
                4, 0, "none");
        option("min-expected", 0.15);   // pushes weaker than this are ignored
        option("sample-ticks", 5);      // ticks of movement observed after knockback
        option("min-response", 0.30);   // fraction of the push that must be visible
        option("buffer", 3.0);
    }

    /** Called from the LivingEntity.takeKnockback mixin, after velocity is set. */
    public void onKnockback(ServerPlayerEntity player, PlayerData data) {
        data.ticksSinceKnockback = 0;
        if (!isEnabled()) {
            return;
        }
        double expected = PlayerUtil.horizontal(player.getVelocity());
        if (expected < opt("min-expected")) {
            data.kbActive = false;
            return;
        }
        data.kbActive = true;
        data.kbStartPos = player.getPos();
        data.kbExpectedH = expected;
        data.kbMaxObservedSpeed = 0;
        data.kbTicks = 0;
    }

    @Override
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || !data.kbActive) {
            return;
        }
        // Conditions that legitimately absorb knockback: abort the measurement.
        if (player.horizontalCollision || data.liquidTicks > 0 || data.climbTicks > 0
                || data.glideTicks > 0 || data.vehicleTicks > 0
                || data.ticksSinceTeleport < 5 || data.suspendTicks > 0
                || data.movementExempt(player, SentinelAC.get().config())) {
            data.kbActive = false;
            return;
        }

        data.kbTicks++;
        data.kbMaxObservedSpeed = Math.max(data.kbMaxObservedSpeed, data.horizSpeed);

        if (data.kbTicks >= opt("sample-ticks")) {
            data.kbActive = false;
            double required = data.kbExpectedH * opt("min-response");
            if (data.kbMaxObservedSpeed < required) {
                data.velocityBuffer++;
                if (data.velocityBuffer >= opt("buffer")) {
                    flag(player, data, 3.0, String.format(Locale.ROOT,
                            "responded %.3f b/t to a %.3f push (%.0f%%)",
                            data.kbMaxObservedSpeed, data.kbExpectedH,
                            100.0 * data.kbMaxObservedSpeed / data.kbExpectedH));
                    data.velocityBuffer = 0;
                }
            } else {
                data.velocityBuffer = Math.max(0, data.velocityBuffer - 1);
            }
        }
    }
}
