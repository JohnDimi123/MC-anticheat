package dev.sentinelac.core;

import dev.sentinelac.config.SentinelConfig;
import dev.sentinelac.util.PlayerUtil;
import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * All per-player state tracked by the anti-cheat. One instance per online
 * player, created on join and discarded on disconnect.
 *
 * <p>Fields are plain public primitives grouped by purpose: this is a hot
 * data object touched every tick for every player, so we deliberately avoid
 * map lookups and getter indirection. All access happens on the server
 * thread (packet hooks fire after Minecraft re-schedules packets onto the
 * main thread), so no synchronization is needed.</p>
 */
public final class PlayerData {

    public final UUID uuid;
    public String name = "?";

    /** Server tick counter value at the last {@link #update}. */
    public long currentTick;

    // ------------------------------------------------------------------
    // Movement snapshot (recomputed every tick from the entity position)
    // ------------------------------------------------------------------
    public Vec3d pos = Vec3d.ZERO;
    public Vec3d lastPos = Vec3d.ZERO;
    public double dx, dy, dz;
    public double lastDy;
    /** Horizontal blocks moved this tick. */
    public double horizSpeed;
    public double lastHorizSpeed;

    /** Ground flag as claimed by the client's movement packets. */
    public boolean claimedGround;
    public boolean wasClaimedGround;
    /** Ground presence verified by the server's own collision query. */
    public boolean hasGroundBelow;

    /** Consecutive ticks with no real ground below (physics truth, not claim). */
    public int airTicks;
    /** Consecutive ticks with real ground below. */
    public int groundTicks;
    /** Blocks fallen since last leaving ground (our own accumulator). */
    public double fallAccum;
    /** Blocks risen since last leaving ground. */
    public double riseSinceGround;
    /** Consecutive airborne ticks with near-zero vertical motion. */
    public int hoverTicks;

    // Recent-condition countdowns (set to N when the condition holds, tick down to 0).
    public int iceTicks;        // recently stood on ice-family blocks
    public int bounceTicks;     // recently touched slime block / bed
    public int liquidTicks;     // recently in water or lava
    public int climbTicks;      // recently on ladder/vine/scaffolding
    public int vehicleTicks;    // recently riding an entity
    public int glideTicks;      // recently elytra-gliding
    public int riptideTicks;    // recently riptide-launched
    public int pushTicks;       // recently pushed upward by server (explosion, piston, wind charge)
    public int suspendTicks;    // recently inside cobweb / powder snow / scaffolding

    public int ticksSinceJoin;
    public int ticksSinceTeleport = 10_000;
    public int ticksSinceKnockback = 10_000;
    public int ticksSinceFirework = 10_000;

    // ------------------------------------------------------------------
    // Packet-rate tracking (millisecond timestamps, trimmed as they age)
    // ------------------------------------------------------------------
    public final ArrayDeque<Long> movePacketTimes = new ArrayDeque<>();
    public final ArrayDeque<Long> swingTimes = new ArrayDeque<>();
    public final ArrayDeque<Long> clickTimes = new ArrayDeque<>();
    public final ArrayDeque<Long> attackTimes = new ArrayDeque<>();

    // ------------------------------------------------------------------
    // Per-check working state (buffers damp single-event noise; a check
    // only flags after its buffer crosses a configurable threshold)
    // ------------------------------------------------------------------
    public double speedBuffer;
    public double flyBuffer;
    public int jesusTicks;
    public double nofallBuffer;
    public int timerConsecutive;
    public double elytraRise;
    public double reachBuffer;
    public double criticalsBuffer;
    public double scaffoldBuffer;
    public double fastBreakBuffer;
    public long autoClickerSustainedStartMs = -1;
    public long lastAutoClickerFlagMs;

    /** Recently attacked entity ids, as {tick, entityId} pairs (KillAura multi-target). */
    public final ArrayDeque<long[]> recentTargets = new ArrayDeque<>();

    /** Recent "clicked while moving" timestamps (InventoryMove). */
    public final ArrayDeque<Long> suspiciousClickTimes = new ArrayDeque<>();

    /** Recent below-feet block placement timestamps (Scaffold). */
    public final ArrayDeque<Long> placeTimes = new ArrayDeque<>();

    // Velocity (anti-knockback) check state.
    public boolean kbActive;
    public Vec3d kbStartPos = Vec3d.ZERO;
    public double kbExpectedH;
    public double kbMaxObservedSpeed;
    public int kbTicks;
    public int velocityBuffer;

    // FastBreak: current block-breaking action.
    public BlockPos digPos;
    public long digStartTick;

    // BadPackets flag cooldowns (avoid alert storms while a bot floods packets).
    public long lastBadPacketFlagTick = -10_000;

    // ------------------------------------------------------------------
    // Violations & alerts
    // ------------------------------------------------------------------
    /** Current violation level per check name. */
    public final Map<String, Double> violations = new HashMap<>();
    /** Last alert time (ms) per check name, for alert cooldowns. */
    public final Map<String, Long> lastAlertMs = new HashMap<>();

    // ------------------------------------------------------------------
    // Chat / moderation
    // ------------------------------------------------------------------
    public long lastChatMs;
    public String lastChatMessage = "";

    /** Manual exemption (from /ac exempt) — checks skip until this wall-clock ms. */
    public long exemptUntilMs;
    /** Staff mode: exempt from checks + implicitly receives alerts. */
    public boolean staffMode;

    // Spectate return state (/ac spectate ... /ac unspectate).
    public boolean spectating;
    public GameMode spectateReturnMode = GameMode.SURVIVAL;
    public Vec3d spectateReturnPos = Vec3d.ZERO;
    public float spectateReturnYaw, spectateReturnPitch;
    public net.minecraft.registry.RegistryKey<net.minecraft.world.World> spectateReturnWorld;

    public PlayerData(UUID uuid) {
        this.uuid = uuid;
    }

    /**
     * Refreshes the movement snapshot from the live entity. Called once per
     * server tick, before the movement checks run.
     */
    public void update(ServerPlayerEntity player, long tick, SentinelConfig config) {
        this.currentTick = tick;
        this.name = player.getGameProfile().getName();

        wasClaimedGround = claimedGround;
        lastPos = pos;
        lastDy = dy;
        lastHorizSpeed = horizSpeed;

        pos = player.getPos();
        if (lastPos == Vec3d.ZERO) {
            lastPos = pos;
        }
        dx = pos.x - lastPos.x;
        dy = pos.y - lastPos.y;
        dz = pos.z - lastPos.z;
        horizSpeed = Math.sqrt(dx * dx + dz * dz);
        double moved = Math.sqrt(dx * dx + dy * dy + dz * dz);

        // Large single-tick jumps are teleports (commands, portals, pearls,
        // respawns). Reset movement accumulators instead of flagging them.
        if (moved > 5.0) {
            ticksSinceTeleport = 0;
            fallAccum = 0;
            riseSinceGround = 0;
            airTicks = 0;
            hoverTicks = 0;
            kbActive = false;
        } else {
            ticksSinceTeleport++;
        }

        claimedGround = player.isOnGround();
        hasGroundBelow = PlayerUtil.hasGroundBelow(player, 0.503);

        if (hasGroundBelow) {
            groundTicks++;
            airTicks = 0;
            fallAccum = 0;
            riseSinceGround = 0;
            hoverTicks = 0;
            BlockState below = PlayerUtil.blockBelow(player, 0.6);
            if (PlayerUtil.isIce(below)) {
                iceTicks = 60;
            }
            if (PlayerUtil.isBouncy(below)) {
                bounceTicks = 60;
            }
        } else {
            airTicks++;
            groundTicks = 0;
            if (dy < 0) {
                fallAccum -= dy;
            } else {
                riseSinceGround += dy;
            }
            if (Math.abs(dy) < 0.03) {
                hoverTicks++;
            } else {
                hoverTicks = 0;
            }
        }

        // Refresh recent-condition countdowns.
        if (player.isTouchingWater() || player.isInLava()) {
            liquidTicks = 30;
        }
        if (player.isClimbing()) {
            climbTicks = 15;
        }
        if (player.hasVehicle()) {
            vehicleTicks = 30;
        }
        if (PlayerUtil.gliding(player)) {
            glideTicks = 40;
        }
        if (player.isUsingRiptide()) {
            riptideTicks = 60;
        }
        // Server-set upward velocity (explosions, pistons, wind charges) —
        // legitimate vertical boosts the client is about to act on.
        if (player.getVelocity().y > 0.42) {
            pushTicks = 40;
        }
        if (PlayerUtil.isSuspending(PlayerUtil.blockAtFeet(player))) {
            suspendTicks = 20;
        }

        if (iceTicks > 0) iceTicks--;
        if (bounceTicks > 0) bounceTicks--;
        if (liquidTicks > 0) liquidTicks--;
        if (climbTicks > 0) climbTicks--;
        if (vehicleTicks > 0) vehicleTicks--;
        if (glideTicks > 0) glideTicks--;
        if (riptideTicks > 0) riptideTicks--;
        if (pushTicks > 0) pushTicks--;
        if (suspendTicks > 0) suspendTicks--;

        ticksSinceJoin++;
        ticksSinceKnockback++;
        ticksSinceFirework++;
    }

    /**
     * Shared exemption for movement checks: game modes and states in which
     * movement anomalies are expected and legitimate.
     */
    public boolean movementExempt(ServerPlayerEntity player, SentinelConfig config) {
        return baseExempt(player)
                || player.getAbilities().allowFlying
                || vehicleTicks > 0
                || suspendTicks > 0
                || ticksSinceJoin < config.general.joinGraceTicks
                || ticksSinceTeleport < config.general.teleportGraceTicks;
    }

    /** Shared exemption for combat / interaction checks. */
    public boolean combatExempt(ServerPlayerEntity player) {
        return baseExempt(player);
    }

    private boolean baseExempt(ServerPlayerEntity player) {
        return player.isSpectator()
                || staffMode
                || spectating
                || System.currentTimeMillis() < exemptUntilMs;
    }

    /** Sum of all current violation levels — a rough "suspicion score". */
    public double totalViolations() {
        double sum = 0;
        for (double v : violations.values()) {
            sum += v;
        }
        return sum;
    }

    /** Trims timestamps older than {@code windowMs} and returns the deque size. */
    public static int countRecent(ArrayDeque<Long> times, long nowMs, long windowMs) {
        while (!times.isEmpty() && nowMs - times.peekFirst() > windowMs) {
            times.pollFirst();
        }
        return times.size();
    }
}
