package dev.sentinelac.stats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.PlayerData;
import net.minecraft.server.network.ServerPlayerEntity;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks and persists per-player statistics (kills, deaths, blocks,
 * playtime, distance, peak suspicion).
 *
 * <p>Data is kept in memory and flushed to a JSON file every five minutes
 * and at server shutdown. All data stays on the server's disk.</p>
 */
public final class StatsManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<UUID, PlayerStats>>() {
    }.getType();
    private static final long SAVE_INTERVAL_TICKS = 6000; // 5 minutes

    private final ConcurrentHashMap<UUID, PlayerStats> stats = new ConcurrentHashMap<>();
    private Path file;
    private boolean dirty;

    public void load(Path configDir) {
        this.file = configDir.resolve("stats.json");
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            Map<UUID, PlayerStats> loaded = GSON.fromJson(reader, MAP_TYPE);
            if (loaded != null) {
                stats.putAll(loaded);
            }
        } catch (Exception e) {
            SentinelAC.LOGGER.error("Failed to load stats.json", e);
        }
    }

    public synchronized void save() {
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file)) {
                GSON.toJson(stats, MAP_TYPE, writer);
            }
            dirty = false;
        } catch (Exception e) {
            SentinelAC.LOGGER.error("Failed to save stats.json", e);
        }
    }

    public void maybeSave(long tick) {
        if (dirty && tick % SAVE_INTERVAL_TICKS == 0) {
            save();
        }
    }

    public PlayerStats get(UUID uuid) {
        return stats.computeIfAbsent(uuid, id -> {
            PlayerStats s = new PlayerStats();
            s.firstJoinMs = System.currentTimeMillis();
            return s;
        });
    }

    /** Stats lookup by last known name, for offline players. */
    public PlayerStats findByName(String name) {
        for (PlayerStats s : stats.values()) {
            if (s.lastKnownName.equalsIgnoreCase(name)) {
                return s;
            }
        }
        return null;
    }

    // ---- Event feeds -------------------------------------------------

    public void onJoin(ServerPlayerEntity player) {
        PlayerStats s = get(player.getUuid());
        s.lastKnownName = player.getGameProfile().getName();
        s.joins++;
        s.lastSeenMs = System.currentTimeMillis();
        dirty = true;
    }

    /** Cheap per-tick accumulation, fed from the already-computed PlayerData. */
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        PlayerStats s = get(player.getUuid());
        s.playtimeTicks++;
        double moved = Math.sqrt(data.dx * data.dx + data.dy * data.dy + data.dz * data.dz);
        if (moved < 5.0) { // don't count teleports as travel
            s.distanceTraveled += moved;
        }
        s.lastSeenMs = System.currentTimeMillis();
        dirty = true;
    }

    public void onDeath(ServerPlayerEntity victim, ServerPlayerEntity killer) {
        get(victim.getUuid()).deaths++;
        if (killer != null) {
            get(killer.getUuid()).kills++;
        }
        dirty = true;
    }

    public void onBlockBroken(ServerPlayerEntity player) {
        get(player.getUuid()).blocksBroken++;
        dirty = true;
    }

    public void onBlockPlaced(ServerPlayerEntity player) {
        get(player.getUuid()).blocksPlaced++;
        dirty = true;
    }

    public void onChat(ServerPlayerEntity player) {
        get(player.getUuid()).chatMessages++;
        dirty = true;
    }

    public void recordSuspicion(ServerPlayerEntity player, double totalVl) {
        PlayerStats s = get(player.getUuid());
        if (totalVl > s.maxSuspicion) {
            s.maxSuspicion = totalVl;
            dirty = true;
        }
    }
}
