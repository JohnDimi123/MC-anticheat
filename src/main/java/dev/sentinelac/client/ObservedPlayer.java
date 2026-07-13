package dev.sentinelac.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side tracking state for one remote player being observed.
 *
 * <p>Everything here is derived from information the server already sends to
 * this client (entity positions, poses, swing animations, the tab-list game
 * mode). Remote positions are interpolated by the client, so all derived
 * values are approximate — the observer checks account for that with rolling
 * windows and generous thresholds.</p>
 */
public final class ObservedPlayer {

    public final UUID uuid;
    public String name = "?";
    public long lastSeenTick;

    // Movement snapshot
    public Vec3d pos = Vec3d.ZERO;
    public Vec3d lastPos = Vec3d.ZERO;
    public double dy;
    public double horizSpeed;
    /** Rolling window of recent horizontal speeds (blocks/tick). */
    public final ArrayDeque<Double> speedWindow = new ArrayDeque<>();

    public boolean groundBelow;
    public int airTicks;
    public double riseSinceGround;
    public int hoverTicks;
    /** Silence after first sighting or a teleport-sized position jump. */
    public int graceTicks = 40;

    /** States in which anomalies are expected (elytra, boats, creative, ...). */
    public boolean exemptState;

    // Swing (click) tracking via the client-simulated swing animation.
    public final ArrayDeque<Long> swingTimes = new ArrayDeque<>();
    private boolean prevSwinging;
    private int prevSwingTicks;

    // Suspicion
    public double suspicion;
    public String lastReason = "";
    public long lastAlertMs;
    public final Map<String, Long> checkCooldowns = new HashMap<>();

    public ObservedPlayer(UUID uuid) {
        this.uuid = uuid;
    }

    /** Refreshes all derived state from the live entity. Runs once per client tick. */
    public void update(AbstractClientPlayerEntity player, ClientWorld world, MinecraftClient client, long tick) {
        lastSeenTick = tick;
        name = player.getGameProfile().getName();

        lastPos = pos;
        pos = player.getPos();
        if (lastPos == Vec3d.ZERO) {
            lastPos = pos;
            graceTicks = 40;
        }
        double dx = pos.x - lastPos.x;
        dy = pos.y - lastPos.y;
        double dz = pos.z - lastPos.z;
        horizSpeed = Math.sqrt(dx * dx + dz * dz);

        // Teleport-sized jumps (pearls, /tp, dimension sync) reset everything.
        if (Math.sqrt(dx * dx + dy * dy + dz * dz) > 8.0) {
            graceTicks = 40;
            airTicks = 0;
            riseSinceGround = 0;
            hoverTicks = 0;
            speedWindow.clear();
        }
        if (graceTicks > 0) {
            graceTicks--;
        }

        groundBelow = hasGroundBelow(player, world);
        if (groundBelow) {
            airTicks = 0;
            riseSinceGround = 0;
            hoverTicks = 0;
        } else {
            airTicks++;
            if (dy > 0) {
                riseSinceGround += dy;
            }
            if (Math.abs(dy) < 0.03) {
                hoverTicks++;
            } else {
                hoverTicks = 0;
            }
        }

        speedWindow.addLast(horizSpeed);
        while (speedWindow.size() > 10) {
            speedWindow.pollFirst();
        }

        // Game mode from the tab list (creative/spectator move legitimately oddly).
        GameMode gameMode = null;
        try {
            if (client.getNetworkHandler() != null) {
                PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(uuid);
                if (entry != null) {
                    gameMode = entry.getGameMode();
                }
            }
        } catch (Exception ignored) {
        }
        exemptState = gameMode == GameMode.CREATIVE
                || gameMode == GameMode.SPECTATOR
                || player.isGliding()
                || player.isUsingRiptide()
                || player.hasVehicle()
                || player.isTouchingWater()
                || player.isClimbing()
                || player.isSleeping();

        // Count swing-animation restarts as clicks. The animation state is
        // driven by the server's animation packets, so this needs no mixin.
        boolean newSwing = player.handSwinging
                && player.handSwingTicks <= 0
                && (!prevSwinging || prevSwingTicks > 0);
        if (newSwing) {
            swingTimes.addLast(System.currentTimeMillis());
            while (swingTimes.size() > 64) {
                swingTimes.pollFirst();
            }
        }
        prevSwinging = player.handSwinging;
        prevSwingTicks = player.handSwingTicks;
    }

    /** Average of the rolling speed window, or 0 while it is still filling. */
    public double averageSpeed() {
        if (speedWindow.size() < 10) {
            return 0;
        }
        double sum = 0;
        for (double s : speedWindow) {
            sum += s;
        }
        return sum / speedWindow.size();
    }

    /** Swings observed in the last {@code windowMs}, trimming old entries. */
    public int swingsInWindow(long windowMs) {
        long now = System.currentTimeMillis();
        while (!swingTimes.isEmpty() && now - swingTimes.peekFirst() > windowMs) {
            swingTimes.pollFirst();
        }
        return swingTimes.size();
    }

    private static boolean hasGroundBelow(AbstractClientPlayerEntity player, ClientWorld world) {
        Box box = player.getBoundingBox();
        Box below = new Box(
                box.minX - 0.0625, box.minY - 0.503, box.minZ - 0.0625,
                box.maxX + 0.0625, box.minY + 0.0625, box.maxZ + 0.0625);
        if (!world.isSpaceEmpty(player, below)) {
            return true;
        }
        return !world.getOtherEntities(player, below).isEmpty();
    }
}
