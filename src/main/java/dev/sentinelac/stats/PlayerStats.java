package dev.sentinelac.stats;

/**
 * Lifetime statistics for one player, persisted to
 * {@code config/sentinelac/stats.json}. Purely local bookkeeping — never
 * transmitted anywhere.
 */
public class PlayerStats {
    public String lastKnownName = "?";
    public long firstJoinMs;
    public long lastSeenMs;
    public int joins;
    public int kills;
    public int deaths;
    public long blocksBroken;
    public long blocksPlaced;
    public long chatMessages;
    public long playtimeTicks;
    public double distanceTraveled;
    /** Highest total suspicion score ever reached (see ViolationManager). */
    public double maxSuspicion;
}
