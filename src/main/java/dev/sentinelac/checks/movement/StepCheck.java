package dev.sentinelac.checks.movement;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects Step cheats: teleporting up full blocks while remaining "on ground".
 *
 * <p>Vanilla players can step up at most 0.6 blocks without leaving the
 * ground; anything higher requires a jump, which produces airborne ticks.
 * A ground→ground transition with a large positive Y delta is the Step
 * signature.</p>
 */
public final class StepCheck extends Check {

    public StepCheck() {
        super("Step", "movement",
                "Stepping up more than vanilla's 0.6 block limit without jumping",
                4, 0, "none");
        option("max-step", 0.9);          // vanilla max is 0.6; margin absorbs desync
        option("jump-boost-bonus", 0.4);  // extra allowance per Jump Boost level
    }

    @Override
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || data.movementExempt(player, SentinelAC.get().config())) {
            return;
        }
        if (data.climbTicks > 0 || data.liquidTicks > 0 || data.bounceTicks > 0
                || data.pushTicks > 0 || data.ticksSinceKnockback < 10) {
            return;
        }

        double maxStep = opt("max-step")
                + opt("jump-boost-bonus") * PlayerUtil.effectLevel(player, StatusEffects.JUMP_BOOST);

        if (data.wasClaimedGround && data.claimedGround && data.dy > maxStep) {
            flag(player, data, 2.0,
                    String.format(Locale.ROOT, "stepped up %.2f blocks (max %.2f)", data.dy, maxStep));
        }
    }
}
