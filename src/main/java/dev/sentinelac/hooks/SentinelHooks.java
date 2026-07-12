package dev.sentinelac.hooks;

import dev.sentinelac.SentinelAC;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Static bridge between mixins and the anti-cheat. Keeps the mixin classes
 * themselves one line long, and guarantees — via blanket catch — that a bug
 * in a check can never propagate an exception into vanilla packet handling.
 *
 * <p>All packet hooks are injected at TAIL, after Minecraft has re-scheduled
 * the packet onto the main server thread, so everything here runs on the
 * main thread.</p>
 */
public final class SentinelHooks {

    private SentinelHooks() {
    }

    public static void onMovePacket(ServerPlayerEntity player) {
        SentinelAC ac = SentinelAC.get();
        if (ac == null || player == null) {
            return;
        }
        try {
            ac.checks().onMovePacket(player);
        } catch (Throwable t) {
            SentinelAC.LOGGER.error("Error in move packet hook", t);
        }
    }

    public static void onSwing(ServerPlayerEntity player) {
        SentinelAC ac = SentinelAC.get();
        if (ac == null || player == null) {
            return;
        }
        try {
            ac.checks().onSwingPacket(player);
        } catch (Throwable t) {
            SentinelAC.LOGGER.error("Error in swing packet hook", t);
        }
    }

    public static void onClickSlot(ServerPlayerEntity player) {
        SentinelAC ac = SentinelAC.get();
        if (ac == null || player == null) {
            return;
        }
        try {
            ac.checks().onClickSlotPacket(player);
        } catch (Throwable t) {
            SentinelAC.LOGGER.error("Error in click slot hook", t);
        }
    }

    public static void onKnockback(ServerPlayerEntity player) {
        SentinelAC ac = SentinelAC.get();
        if (ac == null || player == null) {
            return;
        }
        try {
            ac.checks().onKnockback(player);
        } catch (Throwable t) {
            SentinelAC.LOGGER.error("Error in knockback hook", t);
        }
    }
}
