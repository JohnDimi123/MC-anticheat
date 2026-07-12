package dev.sentinelac.core;

import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns the {@link PlayerData} instances for all online players.
 * Entries are created on join and removed on disconnect, so memory use is
 * strictly proportional to the online player count.
 */
public final class PlayerDataManager {

    private final ConcurrentHashMap<UUID, PlayerData> data = new ConcurrentHashMap<>();

    public PlayerData get(ServerPlayerEntity player) {
        return data.computeIfAbsent(player.getUuid(), PlayerData::new);
    }

    public PlayerData getIfPresent(UUID uuid) {
        return data.get(uuid);
    }

    public void remove(UUID uuid) {
        data.remove(uuid);
    }

    public Collection<PlayerData> all() {
        return data.values();
    }

    public int size() {
        return data.size();
    }
}
