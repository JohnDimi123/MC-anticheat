package dev.sentinelac.checks.movement;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects Timer cheats (game-speed manipulation).
 *
 * <p>A vanilla client sends exactly one movement packet per client tick —
 * 20 per real-time second. Timer cheats speed the whole client up, so the
 * packet rate rises proportionally. We count movement packets against the
 * wall clock (not server ticks, which stretch under lag) and require several
 * consecutive over-rate windows before flagging, which filters out packet
 * bursts after brief network congestion.</p>
 *
 * <p>The check silences itself entirely while the server itself is lagging
 * ({@code max-mspt}), because a struggling server produces bursty packet
 * processing for honest clients.</p>
 */
public final class TimerCheck extends Check {

    public TimerCheck() {
        super("Timer", "movement",
                "Sending movement packets faster than 20/second (game speed hack)",
                5, 0, "none");
        option("max-packets-per-second", 22.0);
        option("consecutive-windows", 3);
        option("max-mspt", 60.0);        // skip while the server is lagging
        option("window-seconds", 3.0);
    }

    /** Called from the packet hook, on the main thread. */
    public void onMovePacket(ServerPlayerEntity player, PlayerData data) {
        long now = System.currentTimeMillis();
        data.movePacketTimes.addLast(now);
        // Keep the deque bounded even if evaluation stalls.
        while (data.movePacketTimes.size() > 256) {
            data.movePacketTimes.pollFirst();
        }
    }

    @Override
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || data.currentTick % 20 != 0) {
            return;
        }
        SentinelAC ac = SentinelAC.get();
        if (data.movementExempt(player, ac.config())) {
            return;
        }
        if (ac.tps().mspt() > opt("max-mspt")) {
            data.timerConsecutive = 0;
            return;
        }

        long windowMs = (long) (opt("window-seconds") * 1000);
        int count = PlayerData.countRecent(data.movePacketTimes, System.currentTimeMillis(), windowMs);
        double perSecond = count / opt("window-seconds");

        if (perSecond > opt("max-packets-per-second")) {
            data.timerConsecutive++;
            if (data.timerConsecutive >= opt("consecutive-windows")) {
                flag(player, data, 2.0 + (perSecond - 20.0) * 0.2,
                        String.format(Locale.ROOT, "%.1f move packets/s (expected 20)", perSecond));
                data.timerConsecutive = 0;
            }
        } else {
            data.timerConsecutive = 0;
        }
    }
}
