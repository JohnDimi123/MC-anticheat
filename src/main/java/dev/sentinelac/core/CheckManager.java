package dev.sentinelac.core;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.checks.combat.AutoClickerCheck;
import dev.sentinelac.checks.combat.CriticalsCheck;
import dev.sentinelac.checks.combat.KillAuraCheck;
import dev.sentinelac.checks.combat.ReachCheck;
import dev.sentinelac.checks.combat.VelocityCheck;
import dev.sentinelac.checks.movement.ElytraCheck;
import dev.sentinelac.checks.movement.FlyCheck;
import dev.sentinelac.checks.movement.JesusCheck;
import dev.sentinelac.checks.movement.NoFallCheck;
import dev.sentinelac.checks.movement.SpeedCheck;
import dev.sentinelac.checks.movement.StepCheck;
import dev.sentinelac.checks.movement.TimerCheck;
import dev.sentinelac.checks.world.BadPacketsCheck;
import dev.sentinelac.checks.world.FastBreakCheck;
import dev.sentinelac.checks.world.InventoryMoveCheck;
import dev.sentinelac.checks.world.ScaffoldCheck;
import dev.sentinelac.config.ConfigManager;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;

/**
 * Owns every check instance, binds them to the config, and routes game
 * events (ticks, packets, interactions) to the checks that care.
 *
 * <p>All entry points run on the server main thread and are wrapped by the
 * caller ({@code SentinelAC} / {@code SentinelHooks}) so a defect in one
 * check can never take down packet handling.</p>
 */
public final class CheckManager {

    // Movement
    public final SpeedCheck speed = new SpeedCheck();
    public final FlyCheck fly = new FlyCheck();
    public final NoFallCheck noFall = new NoFallCheck();
    public final JesusCheck jesus = new JesusCheck();
    public final StepCheck step = new StepCheck();
    public final TimerCheck timer = new TimerCheck();
    public final ElytraCheck elytra = new ElytraCheck();
    // Combat
    public final ReachCheck reach = new ReachCheck();
    public final KillAuraCheck killAura = new KillAuraCheck();
    public final AutoClickerCheck autoClicker = new AutoClickerCheck();
    public final CriticalsCheck criticals = new CriticalsCheck();
    public final VelocityCheck velocity = new VelocityCheck();
    // World / packets
    public final ScaffoldCheck scaffold = new ScaffoldCheck();
    public final FastBreakCheck fastBreak = new FastBreakCheck();
    public final InventoryMoveCheck inventoryMove = new InventoryMoveCheck();
    public final BadPacketsCheck badPackets = new BadPacketsCheck();

    private final List<Check> all = List.of(
            speed, fly, noFall, jesus, step, timer, elytra,
            reach, killAura, autoClicker, criticals, velocity,
            scaffold, fastBreak, inventoryMove, badPackets);

    /** Checks that run every tick for every player, in a fixed order. */
    private final List<Check> tickChecks = List.of(
            speed, fly, noFall, jesus, step, timer, elytra, velocity);

    public List<Check> all() {
        return all;
    }

    public Check byName(String name) {
        for (Check check : all) {
            if (check.getName().equalsIgnoreCase(name)) {
                return check;
            }
        }
        return null;
    }

    /** Binds every check to its config entry. Called at startup and on reload. */
    public void bindConfig(ConfigManager configManager) {
        for (Check check : all) {
            check.bindConfig(configManager);
        }
        configManager.save();
    }

    // ------------------------------------------------------------------
    // Event routing
    // ------------------------------------------------------------------

    /** Per-player tick: refresh the data snapshot, then run movement checks. */
    public void tickPlayer(ServerPlayerEntity player, PlayerData data, long tick) {
        data.update(player, tick, SentinelAC.get().config());
        for (Check check : tickChecks) {
            check.onTick(player, data);
        }
    }

    public void onAttackEntity(ServerPlayerEntity player, Entity target) {
        PlayerData data = SentinelAC.get().players().get(player);
        data.attackTimes.addLast(System.currentTimeMillis());
        while (data.attackTimes.size() > 64) {
            data.attackTimes.pollFirst();
        }
        reach.onAttack(player, data, target);
        killAura.onAttack(player, data, target);
        criticals.onAttack(player, data, target);
    }

    public void onStartDigging(ServerPlayerEntity player, BlockPos pos) {
        PlayerData data = SentinelAC.get().players().get(player);
        fastBreak.onStartDigging(player, data, pos);
    }

    /** @return false to cancel the block break. */
    public boolean onBreakBlock(World world, ServerPlayerEntity player, BlockPos pos, BlockState state) {
        PlayerData data = SentinelAC.get().players().get(player);
        return fastBreak.onBreakBlock(world, player, data, pos, state);
    }

    public void onUseBlock(ServerPlayerEntity player, Hand hand, BlockHitResult hit) {
        PlayerData data = SentinelAC.get().players().get(player);
        scaffold.onPlaceBlock(player, data, hand, hit);
    }

    public void onUseItem(ServerPlayerEntity player, Hand hand) {
        if (player.getStackInHand(hand).isOf(Items.FIREWORK_ROCKET)) {
            PlayerData data = SentinelAC.get().players().get(player);
            elytra.onFireworkUse(data);
        }
    }

    // ---- Packet hooks (via mixins, already on the main thread) ----

    public void onMovePacket(ServerPlayerEntity player) {
        PlayerData data = SentinelAC.get().players().get(player);
        timer.onMovePacket(player, data);
        badPackets.onMovePacket(player, data);
    }

    public void onSwingPacket(ServerPlayerEntity player) {
        PlayerData data = SentinelAC.get().players().get(player);
        data.swingTimes.addLast(System.currentTimeMillis());
        while (data.swingTimes.size() > 128) {
            data.swingTimes.pollFirst();
        }
        autoClicker.onSwing(player, data);
        badPackets.onSwing(player, data);
    }

    public void onClickSlotPacket(ServerPlayerEntity player) {
        PlayerData data = SentinelAC.get().players().get(player);
        data.clickTimes.addLast(System.currentTimeMillis());
        while (data.clickTimes.size() > 128) {
            data.clickTimes.pollFirst();
        }
        inventoryMove.onClickSlot(player, data);
        badPackets.onClickSlot(player, data);
    }

    public void onKnockback(ServerPlayerEntity player) {
        PlayerData data = SentinelAC.get().players().get(player);
        velocity.onKnockback(player, data);
    }
}
