package dev.sentinelac.checks.world;

import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Locale;

/**
 * Detects FastBreak / instant-mine cheats.
 *
 * <p>Method: when digging starts (attack-block event) the position and tick
 * are recorded. When the block actually breaks, the elapsed ticks are
 * compared against the vanilla breaking time computed by the game itself
 * ({@code calcBlockBreakingDelta}), which already accounts for the held tool,
 * enchantments, Haste/Fatigue, and being in water or off the ground. Breaking
 * meaningfully faster than that, repeatedly, is flagged — and can optionally
 * cancel the break outright ({@code cancel-break} option).</p>
 */
public final class FastBreakCheck extends Check {

    public FastBreakCheck() {
        super("FastBreak", "world",
                "Breaking blocks faster than the held tool allows",
                4, 0, "none");
        option("tolerance", 0.65);     // fraction of the expected time that must elapse
        option("min-expected-ticks", 4); // ignore near-instant blocks entirely
        option("buffer", 3.0);
        option("buffer-decay", 0.5);
        option("cancel-break", 0);     // 1 = also cancel breaks that trip the buffer
    }

    /** Called when the player starts digging (attack-block event). */
    public void onStartDigging(ServerPlayerEntity player, PlayerData data, BlockPos pos) {
        data.digPos = pos.toImmutable();
        data.digStartTick = data.currentTick;
    }

    /**
     * Called just before a block break is committed.
     *
     * @return false to cancel the break (only when {@code cancel-break} is on
     *         and the buffer trips).
     */
    public boolean onBreakBlock(World world, ServerPlayerEntity player, PlayerData data,
                                BlockPos pos, BlockState state) {
        if (!isEnabled() || player.isCreative() || data.combatExempt(player)) {
            return true;
        }
        if (data.digPos == null || !data.digPos.equals(pos)) {
            // Desync or ability-based instamine; don't guess, don't flag.
            data.digPos = null;
            return true;
        }
        long elapsed = data.currentTick - data.digStartTick;
        data.digPos = null;

        float delta = state.calcBlockBreakingDelta(player, world, pos);
        if (delta <= 0 || delta >= 1.0f) {
            return true; // unbreakable or instant-break block
        }
        double expectedTicks = Math.ceil(1.0 / delta);
        if (expectedTicks < opt("min-expected-ticks")) {
            return true;
        }

        // Latency allowance: the client started digging earlier than we heard.
        double pingTicks = PlayerUtil.ping(player) / 50.0;
        double required = expectedTicks * opt("tolerance") - pingTicks;

        if (elapsed + 1 < required) {
            data.fastBreakBuffer += 1.0;
            if (data.fastBreakBuffer >= opt("buffer")) {
                flag(player, data, 2.0, String.format(Locale.ROOT,
                        "broke block in %d ticks (expected %.0f)", elapsed, expectedTicks));
                data.fastBreakBuffer = 0;
                if (opt("cancel-break") >= 1) {
                    return false;
                }
            }
        } else {
            data.fastBreakBuffer = Math.max(0, data.fastBreakBuffer - opt("buffer-decay"));
        }
        return true;
    }
}
