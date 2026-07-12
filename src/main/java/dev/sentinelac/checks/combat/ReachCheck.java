package dev.sentinelac.checks.combat;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/**
 * Detects attacks landed beyond the legal interaction range.
 *
 * <p>Method: distance from the attacker's eye to the closest point of the
 * victim's hitbox, measured at attack time. Because the client sees the
 * victim up to a few ticks in the past, the hitbox is expanded by a fixed
 * margin plus a term proportional to the victim's recent speed, and a small
 * latency allowance is added per 100 ms of attacker ping. Two buffered
 * over-reach hits are required before flagging.</p>
 */
public final class ReachCheck extends Check {

    public ReachCheck() {
        super("Reach", "combat",
                "Hitting entities from further away than the game allows",
                4, 0, "none");
        option("tolerance", 0.30);            // flat margin on top of the attack range
        option("hitbox-expansion", 0.35);     // covers client-side interpolation
        option("latency-per-100ms", 0.12);    // extra allowance per 100ms of ping
        option("victim-speed-factor", 3.0);   // hitbox growth per block/tick of victim speed
        option("buffer", 2.0);
        option("buffer-decay", 0.25);
    }

    public void onAttack(ServerPlayerEntity player, PlayerData data, Entity target) {
        if (!isEnabled() || data.combatExempt(player) || player.isCreative()) {
            return;
        }
        SentinelAC ac = SentinelAC.get();
        int ping = PlayerUtil.ping(player);
        if (ping > ac.config().general.maxPingMs || data.ticksSinceTeleport < 20) {
            return; // too laggy / just teleported: measurement would be unfair
        }

        // Victim movement makes the client-visible position lag behind reality.
        double victimSpeed;
        if (target instanceof ServerPlayerEntity victimPlayer) {
            PlayerData victimData = ac.players().get(victimPlayer);
            victimSpeed = victimData.horizSpeed;
            if (victimData.ticksSinceTeleport < 20) {
                return; // victim just teleported; positions are unreliable
            }
        } else {
            victimSpeed = PlayerUtil.horizontal(target.getVelocity());
        }

        double expansion = opt("hitbox-expansion")
                + Math.min(1.0, victimSpeed * opt("victim-speed-factor"));
        Box box = target.getBoundingBox().expand(expansion);

        Vec3d eye = player.getEyePos();
        double distance = PlayerUtil.distanceToBox(eye, box);
        double max = PlayerUtil.entityInteractionRange(player)
                + opt("tolerance")
                + (ping / 100.0) * opt("latency-per-100ms");

        if (distance > max) {
            data.reachBuffer += 1.0;
            if (data.reachBuffer >= opt("buffer")) {
                flag(player, data, 2.0 + (distance - max) * 3.0,
                        String.format(Locale.ROOT, "hit from %.2f blocks (max %.2f)", distance, max));
                data.reachBuffer = 0;
            }
        } else {
            data.reachBuffer = Math.max(0, data.reachBuffer - opt("buffer-decay"));
        }
    }
}
