package dev.sentinelac.checks.movement;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects flight: hovering mid-air and rising higher than a jump can reach.
 *
 * <p>Two independent signals:</p>
 * <ul>
 *   <li><b>Hover</b> — many consecutive airborne ticks with near-zero vertical
 *       motion. Vanilla gravity never allows this outside of exempted states.</li>
 *   <li><b>Ascend</b> — cumulative rise since leaving the ground exceeding the
 *       maximum jump height (adjusted for Jump Boost).</li>
 * </ul>
 *
 * <p>Exempt: fly permission, elytra, riptide, climbing, liquids, levitation,
 * slow falling, slime/bed bounces, server-side pushes (explosions, pistons,
 * wind charges), knockback, teleport/join grace.</p>
 */
public final class FlyCheck extends Check {

    public FlyCheck() {
        super("Fly", "movement",
                "Hovering or ascending in ways vanilla gravity does not allow",
                5, 0, "none");
        option("hover-min-air-ticks", 20);  // must be airborne this long before hover counts
        option("hover-ticks", 15);          // near-zero-motion ticks that trigger a flag
        option("max-jump-height", 1.35);    // vanilla jump reaches ~1.25 blocks
        option("jump-boost-bonus", 0.75);   // extra allowed rise per Jump Boost level
    }

    @Override
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || data.movementExempt(player, SentinelAC.get().config())) {
            return;
        }
        if (data.liquidTicks > 0 || data.climbTicks > 0 || data.glideTicks > 0
                || data.riptideTicks > 0 || data.pushTicks > 0 || data.bounceTicks > 0
                || data.ticksSinceKnockback < 20
                || PlayerUtil.effectLevel(player, StatusEffects.LEVITATION) > 0
                || PlayerUtil.effectLevel(player, StatusEffects.SLOW_FALLING) > 0) {
            return;
        }

        // Signal 1: hovering.
        if (data.airTicks > opt("hover-min-air-ticks") && data.hoverTicks >= opt("hover-ticks")) {
            flag(player, data, 2.0,
                    String.format(Locale.ROOT, "hovering for %d ticks at y=%.1f", data.hoverTicks, data.pos.y));
            data.hoverTicks = 0;
        }

        // Signal 2: rising higher than any jump allows.
        double maxRise = opt("max-jump-height")
                + opt("jump-boost-bonus") * PlayerUtil.effectLevel(player, StatusEffects.JUMP_BOOST);
        if (data.riseSinceGround > maxRise + 0.5) {
            flag(player, data, 1.5 + (data.riseSinceGround - maxRise),
                    String.format(Locale.ROOT, "rose %.2f blocks (max %.2f)", data.riseSinceGround, maxRise));
            // Avoid re-flagging every tick of the same flight arc.
            data.riseSinceGround = 0;
        }
    }
}
