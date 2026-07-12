package dev.sentinelac.checks.movement;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects elytra exploits: impossible glide speeds and sustained climbing
 * without any boost source.
 *
 * <p>Firework boosts and riptide launches are tracked and grant a grace
 * window; pitch-up gliding legitimately trades speed for a little height, so
 * the climb threshold is generous.</p>
 */
public final class ElytraCheck extends Check {

    public ElytraCheck() {
        super("Elytra", "movement",
                "Gliding faster or climbing higher than elytra physics allow",
                5, 0, "none");
        option("max-speed", 2.6);          // blocks/tick; firework boost peaks ~1.7
        option("boost-grace-ticks", 80);   // window after a firework/riptide where speed is free
        option("max-unboosted-rise", 18.0);
    }

    @Override
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled()) {
            return;
        }
        if (!PlayerUtil.gliding(player)) {
            data.elytraRise = 0;
            return;
        }
        if (data.movementExempt(player, SentinelAC.get().config())
                || data.riptideTicks > 0 || data.pushTicks > 0
                || data.ticksSinceKnockback < 15) {
            return;
        }

        boolean boosted = data.ticksSinceFirework < opt("boost-grace-ticks");
        double speed = Math.sqrt(data.dx * data.dx + data.dy * data.dy + data.dz * data.dz);

        if (!boosted && speed > opt("max-speed")) {
            flag(player, data, 1.5 + (speed - opt("max-speed")),
                    String.format(Locale.ROOT, "glide speed %.2f b/t without boost", speed));
        }

        // Net climb tracking: rises add, descents pay the debt back.
        data.elytraRise = Math.max(0, data.elytraRise + data.dy);
        if (!boosted && data.elytraRise > opt("max-unboosted-rise")) {
            flag(player, data, 2.0,
                    String.format(Locale.ROOT, "climbed %.1f blocks while gliding without boost", data.elytraRise));
            data.elytraRise = 0;
        }
    }

    /** Called when the player uses a firework rocket (boost bookkeeping). */
    public void onFireworkUse(PlayerData data) {
        data.ticksSinceFirework = 0;
    }
}
