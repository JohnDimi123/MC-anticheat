package dev.sentinelac.util;

/**
 * Lightweight TPS / MSPT tracker fed by server tick start/end events.
 * Uses exponential moving averages, so cost per tick is a few arithmetic ops.
 *
 * <p>Checks consult {@link #mspt()} to silence themselves during server lag
 * spikes (a lagging server makes honest clients look like Timer cheats).</p>
 */
public final class TpsTracker {

    private static final double ALPHA = 0.05;

    private long tickStartNs = -1;
    private long lastTickStartNs = -1;
    private double avgTickIntervalMs = 50.0;
    private double avgMsptMs = 0.0;

    public void onTickStart() {
        long now = System.nanoTime();
        if (lastTickStartNs > 0) {
            double intervalMs = (now - lastTickStartNs) / 1_000_000.0;
            avgTickIntervalMs += ALPHA * (intervalMs - avgTickIntervalMs);
        }
        lastTickStartNs = now;
        tickStartNs = now;
    }

    public void onTickEnd() {
        if (tickStartNs > 0) {
            double msptMs = (System.nanoTime() - tickStartNs) / 1_000_000.0;
            avgMsptMs += ALPHA * (msptMs - avgMsptMs);
        }
    }

    /** Average milliseconds spent computing each tick. */
    public double mspt() {
        return avgMsptMs;
    }

    /** Smoothed ticks per second, capped at 20. */
    public double tps() {
        if (avgTickIntervalMs <= 0) {
            return 20.0;
        }
        return Math.min(20.0, 1000.0 / avgTickIntervalMs);
    }
}
