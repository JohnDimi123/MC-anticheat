package dev.sentinelac.checks.combat;

import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Detects KillAura through several independent behavioral signals:
 *
 * <ul>
 *   <li><b>Angle</b> — hitting a target far outside the attacker's view cone.
 *       Vanilla attacks require the crosshair to be on the target.</li>
 *   <li><b>Multi-target</b> — attacking several distinct entities within a
 *       short window (aura sweeps).</li>
 *   <li><b>Impossible state</b> — attacking while sleeping, or while actively
 *       using an item (eating, drawing a bow), which the vanilla client
 *       cannot do.</li>
 * </ul>
 */
public final class KillAuraCheck extends Check {

    public KillAuraCheck() {
        super("KillAura", "combat",
                "Automated combat: hits outside the view cone, target sweeping, impossible attack states",
                5, 0, "none");
        option("max-angle", 80.0);          // degrees between look vector and target direction
        option("min-angle-distance", 1.5);  // ignore angle at point-blank (box geometry is noisy)
        option("switch-window-ticks", 12);
        option("max-targets", 3);           // distinct victims in the window before flagging
    }

    public void onAttack(ServerPlayerEntity player, PlayerData data, Entity target) {
        if (!isEnabled() || data.combatExempt(player)) {
            return;
        }

        // Impossible attack states.
        if (player.isSleeping()) {
            flag(player, data, 5.0, "attacked while sleeping");
            return;
        }
        if (player.isUsingItem()) {
            flag(player, data, 1.5, "attacked while using an item");
        }

        // Angle check: is the victim inside the attacker's view cone?
        Vec3d toTarget = target.getBoundingBox().getCenter().subtract(player.getEyePos());
        double distance = toTarget.length();
        if (distance > opt("min-angle-distance")) {
            Vec3d look = player.getRotationVector();
            double dot = look.normalize().dotProduct(toTarget.normalize());
            double angle = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot))));
            if (angle > opt("max-angle")) {
                flag(player, data, 2.5, String.format(Locale.ROOT,
                        "hit %.1f° outside view (dist %.1f)", angle, distance));
            }
        }

        // Multi-target sweep detection.
        long window = (long) opt("switch-window-ticks");
        data.recentTargets.addLast(new long[]{data.currentTick, target.getId()});
        while (!data.recentTargets.isEmpty()
                && data.currentTick - data.recentTargets.peekFirst()[0] > window) {
            data.recentTargets.pollFirst();
        }
        Set<Long> distinct = new HashSet<>();
        for (long[] entry : data.recentTargets) {
            distinct.add(entry[1]);
        }
        if (distinct.size() >= opt("max-targets")) {
            flag(player, data, 3.0, String.format(Locale.ROOT,
                    "%d distinct targets in %d ticks", distinct.size(), (int) window));
            data.recentTargets.clear();
        }
    }
}
