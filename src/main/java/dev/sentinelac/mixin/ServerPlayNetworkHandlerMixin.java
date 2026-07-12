package dev.sentinelac.mixin;

import dev.sentinelac.hooks.SentinelHooks;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Thin packet-observation hooks. Fabric API has no events for raw movement /
 * swing / slot-click packets, so these three injections provide the packet
 * counting used by the Timer, AutoClicker, InventoryMove and BadPackets
 * checks.
 *
 * <p>Design notes:</p>
 * <ul>
 *   <li>Injected at {@code TAIL}: vanilla packet handlers first re-schedule
 *       themselves onto the main server thread (the netty-thread invocation
 *       exits early via {@code OffThreadException}), so TAIL runs exactly
 *       once, on the main thread, per packet.</li>
 *   <li>{@code require = 0}: if a future Minecraft version renames a target
 *       method, the injection is skipped instead of crashing the game — the
 *       affected checks simply stop receiving data while every other
 *       detection keeps working.</li>
 *   <li>No packet contents are captured; the hooks only observe that a
 *       packet of the given type arrived.</li>
 * </ul>
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {

    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onPlayerMove", at = @At("TAIL"), require = 0)
    private void sentinelac$onPlayerMove(CallbackInfo ci) {
        SentinelHooks.onMovePacket(this.player);
    }

    @Inject(method = "onHandSwing", at = @At("TAIL"), require = 0)
    private void sentinelac$onHandSwing(CallbackInfo ci) {
        SentinelHooks.onSwing(this.player);
    }

    @Inject(method = "onClickSlot", at = @At("TAIL"), require = 0)
    private void sentinelac$onClickSlot(CallbackInfo ci) {
        SentinelHooks.onClickSlot(this.player);
    }
}
