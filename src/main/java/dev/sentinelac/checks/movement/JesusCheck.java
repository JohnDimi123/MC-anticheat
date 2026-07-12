package dev.sentinelac.checks.movement;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;

/**
 * Detects walking on the surface of water/lava ("Jesus").
 *
 * <p>Method: the player moves horizontally with a stable Y while the block
 * directly under their feet is a collision-free fluid and they are not
 * actually in the water. Legitimate cases are excluded structurally: boats
 * are vehicles (exempt), Frost Walker turns the surface into frosted ice (not
 * a fluid), lily pads / waterlogged slabs have collision shapes, swimming
 * players are touching water.</p>
 */
public final class JesusCheck extends Check {

    public JesusCheck() {
        super("Jesus", "movement",
                "Walking on the surface of liquids",
                4, 0, "none");
        option("min-ticks", 8);       // consecutive water-walking ticks before flagging
        option("min-horiz-speed", 0.08);
    }

    @Override
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || data.movementExempt(player, SentinelAC.get().config())) {
            return;
        }
        if (player.isTouchingWater() || player.isSwimming() || data.glideTicks > 0) {
            data.jesusTicks = 0;
            return;
        }

        ServerWorld world = PlayerUtil.world(player);
        BlockPos below = BlockPos.ofFloored(player.getX(), player.getBoundingBox().minY - 0.2, player.getZ());
        FluidState fluid = world.getFluidState(below);
        boolean overFluid = (fluid.isIn(FluidTags.WATER) || fluid.isIn(FluidTags.LAVA))
                && world.getBlockState(below).getCollisionShape(world, below).isEmpty();

        boolean walking = (data.claimedGround || Math.abs(data.dy) < 0.02)
                && data.horizSpeed > opt("min-horiz-speed");

        if (overFluid && walking) {
            data.jesusTicks++;
            if (data.jesusTicks >= opt("min-ticks")) {
                flag(player, data, 2.0, String.format(Locale.ROOT,
                        "walked on fluid for %d ticks (speed %.2f)", data.jesusTicks, data.horizSpeed));
                data.jesusTicks = 0;
            }
        } else if (data.jesusTicks > 0) {
            data.jesusTicks--;
        }
    }
}
