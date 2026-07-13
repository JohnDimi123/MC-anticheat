package dev.sentinelac.client;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.config.SentinelConfig;
import dev.sentinelac.util.TextUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side "observer mode": scores the visible behaviour of other players
 * on whatever server (or singleplayer world) you are in.
 *
 * <p>Detections (all heuristic — see config javadoc):</p>
 * <ul>
 *   <li><b>Speed</b> — rolling-average horizontal speed beyond anything
 *       reachable with Speed II + sprint-jumping.</li>
 *   <li><b>Fly</b> — hovering mid-air, or rising far beyond jump height,
 *       with elytra/riptide/vehicles/water/climbing excluded.</li>
 *   <li><b>FastClicks</b> — arm-swing rate beyond human clicking, with a
 *       raycast test to skip players who are visibly mining a block.</li>
 * </ul>
 *
 * <p>Everything is local: this reads the client's world state and renders to
 * the HUD/chat. Nothing is sent to the server or anywhere else.</p>
 */
public final class ObserverManager {

    private final Map<UUID, ObservedPlayer> players = new HashMap<>();
    private long tick;

    public void tick(MinecraftClient client) {
        SentinelConfig.Client cfg = SentinelAC.get().config().client;
        ClientWorld world = client.world;
        if (!cfg.observerEnabled || world == null || client.player == null) {
            if (!players.isEmpty()) {
                players.clear();
            }
            return;
        }
        tick++;

        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            if (player == client.player) {
                continue;
            }
            ObservedPlayer data = players.computeIfAbsent(player.getUuid(), ObservedPlayer::new);
            data.update(player, world, client, tick);
            check(client, world, player, data, cfg);
        }

        if (tick % 20 == 0) {
            for (ObservedPlayer data : players.values()) {
                data.suspicion = Math.max(0, data.suspicion - cfg.suspicionDecayPerSecond);
            }
            players.values().removeIf(data -> tick - data.lastSeenTick > 600);
        }
    }

    private void check(MinecraftClient client, ClientWorld world,
                       AbstractClientPlayerEntity player, ObservedPlayer data,
                       SentinelConfig.Client cfg) {
        if (data.graceTicks > 0 || data.exemptState) {
            return;
        }

        // Speed: rolling average filters out knockback spikes and lag jitter.
        double avg = data.averageSpeed();
        if (avg > cfg.maxAverageSpeed) {
            flag(client, data, cfg, "Speed", 1.5,
                    String.format(Locale.ROOT, "avg %.2f b/t", avg));
        }

        // Fly: hovering.
        if (data.airTicks > cfg.hoverMinAirTicks && data.hoverTicks >= cfg.hoverTicks) {
            flag(client, data, cfg, "Fly", 2.0, "hovering " + data.hoverTicks + " ticks");
            data.hoverTicks = 0;
        }

        // Fly: climbing far beyond jump height (pearls arrive as teleports and
        // are covered by the grace window).
        if (data.riseSinceGround > cfg.maxRise) {
            flag(client, data, cfg, "Fly", 2.0,
                    String.format(Locale.ROOT, "rose %.1f blocks", data.riseSinceGround));
            data.riseSinceGround = 0;
        }

        // FastClicks: swing-animation rate. Mining swings once per tick, so
        // skip players whose crosshair is on a block within reach.
        double swingsPerSecond = data.swingsInWindow(2000) / 2.0;
        if (swingsPerSecond > cfg.maxSwingsPerSecond && !isLikelyMining(world, player)) {
            flag(client, data, cfg, "FastClicks", 1.0,
                    String.format(Locale.ROOT, "%.0f swings/s", swingsPerSecond));
        }
    }

    /** True when the player's look ray hits a block within mining reach. */
    private boolean isLikelyMining(ClientWorld world, AbstractClientPlayerEntity player) {
        try {
            Vec3d eye = player.getEyePos();
            Vec3d end = eye.add(player.getRotationVector().multiply(4.6));
            HitResult hit = world.raycast(new RaycastContext(eye, end,
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
            return hit != null && hit.getType() == HitResult.Type.BLOCK;
        } catch (Exception e) {
            return true; // if in doubt, don't flag
        }
    }

    private void flag(MinecraftClient client, ObservedPlayer data, SentinelConfig.Client cfg,
                      String check, double weight, String detail) {
        long now = System.currentTimeMillis();
        Long cooldown = data.checkCooldowns.get(check);
        if (cooldown != null && now - cooldown < 2000) {
            return;
        }
        data.checkCooldowns.put(check, now);
        data.suspicion += weight;
        data.lastReason = check + ": " + detail;

        if (cfg.chatAlerts && data.suspicion >= cfg.alertSuspicion
                && now - data.lastAlertMs > 5000 && client.player != null) {
            data.lastAlertMs = now;
            client.player.sendMessage(TextUtil.prefix()
                    .append(Text.literal(data.name).formatted(Formatting.RED))
                    .append(Text.literal(" suspicious — " + data.lastReason)
                            .formatted(Formatting.GRAY))
                    .append(Text.literal(String.format(Locale.ROOT, " (score %.1f)", data.suspicion))
                            .formatted(Formatting.GOLD)), false);
        }
    }

    /** Most suspicious currently-tracked players, highest score first. */
    public List<ObservedPlayer> topSuspects(int limit) {
        List<ObservedPlayer> list = new ArrayList<>();
        for (ObservedPlayer data : players.values()) {
            if (data.suspicion >= 0.5) {
                list.add(data);
            }
        }
        list.sort((a, b) -> Double.compare(b.suspicion, a.suspicion));
        return list.size() > limit ? list.subList(0, limit) : list;
    }

    public int trackedCount() {
        return players.size();
    }

    /** Tracking data for one player, or null if they haven't been seen yet. */
    public ObservedPlayer get(UUID uuid) {
        return players.get(uuid);
    }
}
