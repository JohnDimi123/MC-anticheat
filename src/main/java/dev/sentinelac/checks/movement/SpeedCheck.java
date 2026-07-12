package dev.sentinelac.checks.movement;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects horizontal movement faster than what vanilla mechanics allow.
 *
 * <p>Method: compare per-tick horizontal displacement against a dynamic cap
 * built from the player's context (ground/air, Speed effect, recent ice,
 * sprint-jump grace). Excess is accumulated in a buffer, so a single lag
 * artifact never flags — only sustained overshoot does.</p>
 *
 * <p>Exempt: creative/spectator/fly, vehicles, elytra, riptide, knockback,
 * liquids, climbing, teleport/join grace.</p>
 */
public final class SpeedCheck extends Check {

    public SpeedCheck() {
        super("Speed", "movement",
                "Moving horizontally faster than vanilla mechanics allow",
                5, 0, "none");
        option("max-ground", 0.40);        // blocks/tick on the ground (sprint ≈ 0.28)
        option("max-air", 0.47);           // blocks/tick airborne (sprint-jump bursts)
        option("ice-multiplier", 2.1);     // cap multiplier while ice momentum is live
        option("jump-boost-per-level", 0.05);
        option("speed-effect-per-level", 0.2); // +20% per Speed level (vanilla accurate)
        option("buffer-limit", 3.0);       // blocks of accumulated overshoot before flagging
        option("buffer-decay", 0.15);
    }

    @Override
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || data.movementExempt(player, SentinelAC.get().config())) {
            return;
        }
        if (data.liquidTicks > 0 || data.climbTicks > 0 || data.glideTicks > 0
                || data.riptideTicks > 0 || data.pushTicks > 0
                || data.ticksSinceKnockback < 15) {
            data.speedBuffer = 0;
            return;
        }

        double max = data.airTicks > 0 ? opt("max-air") : opt("max-ground");

        int speedLevel = PlayerUtil.effectLevel(player, StatusEffects.SPEED);
        max *= 1.0 + opt("speed-effect-per-level") * speedLevel;

        int jumpLevel = PlayerUtil.effectLevel(player, StatusEffects.JUMP_BOOST);
        max += opt("jump-boost-per-level") * jumpLevel;

        if (data.iceTicks > 0) {
            max *= opt("ice-multiplier");
        }
        // Sprint-jump acceleration burst right after leaving the ground.
        if (data.airTicks >= 1 && data.airTicks <= 3) {
            max += 0.15;
        }

        if (data.horizSpeed > max) {
            data.speedBuffer += data.horizSpeed - max;
            if (data.speedBuffer > opt("buffer-limit")) {
                flag(player, data, 1.0 + (data.horizSpeed - max) * 2.0,
                        String.format(Locale.ROOT, "speed=%.3f max=%.3f b/t", data.horizSpeed, max));
                data.speedBuffer *= 0.5;
            }
        } else {
            data.speedBuffer = Math.max(0, data.speedBuffer - opt("buffer-decay"));
        }
    }
}
