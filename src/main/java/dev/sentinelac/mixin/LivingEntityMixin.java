package dev.sentinelac.mixin;

import dev.sentinelac.hooks.SentinelHooks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes knockback application for the Velocity (anti-knockback) check.
 *
 * <p>Injected at {@code TAIL} of {@code takeKnockback}, i.e. after the new
 * velocity — including knockback-resistance reduction — has been written, so
 * the check reads exactly the push the client is required to act on.
 * {@code require = 0} keeps a future rename from crashing the game; the
 * Velocity check would simply go dormant.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Inject(method = "takeKnockback", at = @At("TAIL"), require = 0)
    private void sentinelac$afterKnockback(double strength, double x, double z, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity serverPlayer) {
            SentinelHooks.onKnockback(serverPlayer);
        }
    }
}
