package dev.sentinelac.util;

import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Small helpers around player state.
 *
 * <p><strong>Maintenance note:</strong> this class intentionally concentrates
 * the handful of Minecraft API calls whose Yarn names have shifted between
 * 1.21.x releases (world access, latency, gliding, attribute ids). If a future
 * Minecraft/Yarn bump breaks compilation, the fix is almost always a one-line
 * change here rather than a hunt through every check.</p>
 */
public final class PlayerUtil {

    private PlayerUtil() {
    }

    /** The server world the player is currently in. */
    public static ServerWorld world(ServerPlayerEntity player) {
        return (ServerWorld) player.getEntityWorld();
    }

    /** Player network round-trip latency in milliseconds. */
    public static int ping(ServerPlayerEntity player) {
        return player.networkHandler.getLatency();
    }

    /** True while the player is gliding with an elytra. */
    public static boolean gliding(ServerPlayerEntity player) {
        return player.isGliding();
    }

    /** Base entity-attack range attribute (3.0 in vanilla survival). */
    public static double entityInteractionRange(ServerPlayerEntity player) {
        return player.getAttributeValue(EntityAttributes.ENTITY_INTERACTION_RANGE);
    }

    /** Amplifier + 1 of a status effect, or 0 when the player doesn't have it. */
    public static int effectLevel(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance == null ? 0 : instance.getAmplifier() + 1;
    }

    /**
     * Whether anything solid (blocks, world border, or ridable entities such
     * as boats and shulkers) exists within {@code depth} blocks below the
     * player's bounding box. This is the server's own idea of "standing on
     * ground", independent of what the client claims in its packets.
     */
    public static boolean hasGroundBelow(ServerPlayerEntity player, double depth) {
        Box box = player.getBoundingBox();
        Box below = new Box(
                box.minX - 0.0625, box.minY - depth, box.minZ - 0.0625,
                box.maxX + 0.0625, box.minY + 0.0625, box.maxZ + 0.0625);
        ServerWorld world = world(player);
        if (!world.isSpaceEmpty(player, below)) {
            return true;
        }
        // Standing on top of entities (boats, shulkers, etc.) is legitimate.
        return !world.getOtherEntities(player, below).isEmpty();
    }

    /** Block state directly below the player's feet at the given distance. */
    public static BlockState blockBelow(ServerPlayerEntity player, double distance) {
        BlockPos pos = BlockPos.ofFloored(player.getX(), player.getBoundingBox().minY - distance, player.getZ());
        return world(player).getBlockState(pos);
    }

    /** Block state at the player's feet (used for cobweb / powder snow). */
    public static BlockState blockAtFeet(ServerPlayerEntity player) {
        BlockPos pos = BlockPos.ofFloored(player.getX(), player.getBoundingBox().minY + 0.1, player.getZ());
        return world(player).getBlockState(pos);
    }

    /** Ice-family blocks accelerate horizontal movement well past normal caps. */
    public static boolean isIce(BlockState state) {
        return state.isOf(Blocks.ICE)
                || state.isOf(Blocks.PACKED_ICE)
                || state.isOf(Blocks.BLUE_ICE)
                || state.isOf(Blocks.FROSTED_ICE);
    }

    /** Blocks that legitimately bounce players upward. */
    public static boolean isBouncy(BlockState state) {
        return state.isOf(Blocks.SLIME_BLOCK) || state.getBlock() instanceof BedBlock;
    }

    /** Blocks that suspend the player mid-air (client reports odd ground states inside them). */
    public static boolean isSuspending(BlockState state) {
        return state.isOf(Blocks.COBWEB)
                || state.isOf(Blocks.POWDER_SNOW)
                || state.isOf(Blocks.SCAFFOLDING);
    }

    /** Teleports a player, keeping velocity reset semantics of vanilla /tp. */
    public static void teleport(ServerPlayerEntity player, ServerWorld world,
                                Vec3d pos, float yaw, float pitch) {
        player.teleport(world, pos.x, pos.y, pos.z, java.util.Set.of(), yaw, pitch, false);
    }

    /** Horizontal (XZ) length of a vector. */
    public static double horizontal(Vec3d v) {
        return Math.sqrt(v.x * v.x + v.z * v.z);
    }

    /**
     * Distance from a point to the closest point of a box; 0 if inside.
     * Used by the Reach check (eye position vs. target hitbox).
     */
    public static double distanceToBox(Vec3d point, Box box) {
        double dx = Math.max(Math.max(box.minX - point.x, 0.0), point.x - box.maxX);
        double dy = Math.max(Math.max(box.minY - point.y, 0.0), point.y - box.maxY);
        double dz = Math.max(Math.max(box.minZ - point.z, 0.0), point.z - box.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
