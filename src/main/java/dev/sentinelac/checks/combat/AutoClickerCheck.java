package dev.sentinelac.checks.combat;

import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects auto-clickers from arm-swing cadence.
 *
 * <p>Three signals:</p>
 * <ul>
 *   <li><b>Burst CPS</b> — clicks per second over a 1s window above a hard cap
 *       (world-class jitter-clickers reach ~16; 20+ is machine territory).</li>
 *   <li><b>Sustained CPS</b> — a high rate held continuously for many seconds,
 *       which human hands cannot do.</li>
 *   <li><b>Robotic consistency</b> — the standard deviation of click intervals
 *       across a sample; humans are noisy, timers are not.</li>
 * </ul>
 *
 * <p>Swings produced by block mining are excluded (mining swings once per
 * tick and would look like 20 CPS), using the FastBreak dig-state tracking.</p>
 */
public final class AutoClickerCheck extends Check {

    public AutoClickerCheck() {
        super("AutoClicker", "combat",
                "Clicking faster, longer, or more consistently than a human hand",
                5, 0, "none");
        option("max-cps", 20.0);
        option("sustained-cps", 13.0);
        option("sustained-seconds", 8.0);
        option("consistency-sample", 20);   // intervals in the deviation sample
        option("consistency-min-cps", 8.0);
        option("consistency-max-std-ms", 5.0);
        option("flag-cooldown-ms", 3000);
    }

    /**
     * Called for every hand-swing packet, on the main thread. The swing
     * timestamp has already been recorded in {@code data.swingTimes} by
     * {@code CheckManager} (shared with BadPackets).
     */
    public void onSwing(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || data.combatExempt(player)) {
            return;
        }
        long now = System.currentTimeMillis();

        // Ignore swings that belong to block mining: vanilla mining swings
        // once per tick and would look like 20 CPS.
        if (data.digPos != null && data.currentTick - data.digStartTick < 200) {
            return;
        }
        if (now - data.lastAutoClickerFlagMs < opt("flag-cooldown-ms")) {
            return;
        }

        // Signal 1: burst CPS over the last second.
        int lastSecond = 0;
        for (long t : data.swingTimes) {
            if (now - t <= 1000) {
                lastSecond++;
            }
        }
        if (lastSecond > opt("max-cps")) {
            data.lastAutoClickerFlagMs = now;
            flag(player, data, 3.0, lastSecond + " clicks in one second");
            return;
        }

        // Signal 2: sustained CPS.
        int inFiveSeconds = PlayerData.countRecent(data.swingTimes, now, 5000);
        double cps5 = inFiveSeconds / 5.0;
        if (cps5 >= opt("sustained-cps")) {
            if (data.autoClickerSustainedStartMs < 0) {
                data.autoClickerSustainedStartMs = now;
            } else if (now - data.autoClickerSustainedStartMs >= opt("sustained-seconds") * 1000) {
                data.lastAutoClickerFlagMs = now;
                data.autoClickerSustainedStartMs = -1;
                flag(player, data, 2.5, String.format(Locale.ROOT,
                        "%.1f CPS sustained for %.0fs", cps5, opt("sustained-seconds")));
                return;
            }
        } else {
            data.autoClickerSustainedStartMs = -1;
        }

        // Signal 3: robotic interval consistency.
        int sample = (int) opt("consistency-sample");
        if (data.swingTimes.size() >= sample + 1 && cps5 >= opt("consistency-min-cps")) {
            Long[] times = data.swingTimes.toArray(new Long[0]);
            int n = times.length;
            double mean = 0;
            double[] intervals = new double[sample];
            for (int i = 0; i < sample; i++) {
                intervals[i] = times[n - 1 - i] - times[n - 2 - i];
                mean += intervals[i];
            }
            mean /= sample;
            double variance = 0;
            for (double interval : intervals) {
                variance += (interval - mean) * (interval - mean);
            }
            double std = Math.sqrt(variance / sample);
            if (std < opt("consistency-max-std-ms")) {
                data.lastAutoClickerFlagMs = now;
                flag(player, data, 3.0, String.format(Locale.ROOT,
                        "interval deviation %.1fms over %d clicks (%.1f CPS)", std, sample, cps5));
            }
        }
    }
}
