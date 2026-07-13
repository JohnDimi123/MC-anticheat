package dev.sentinelac.config;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Root configuration object, serialized to
 * {@code config/sentinelac/config.json} with Gson.
 *
 * <p>Every field has a safe default, so a missing or partially filled config
 * file always produces a working setup. Unknown keys in the file are ignored;
 * missing keys are re-added with defaults on the next save.</p>
 */
public class SentinelConfig {

    public General general = new General();
    public Chat chat = new Chat();
    public Webhook webhook = new Webhook();
    public Client client = new Client();

    /** Per-check settings, keyed by lower-case check name (e.g. {@code "speed"}). */
    public Map<String, CheckConfig> checks = new LinkedHashMap<>();

    /** General behaviour of the anti-cheat. */
    public static class General {
        /** Vanilla permission level required to use /anticheat. */
        public int commandPermissionLevel = 2;
        /** Vanilla permission level required to receive alerts. */
        public int alertPermissionLevel = 2;
        /** Minimum seconds between two alerts for the same player+check pair. */
        public int alertCooldownSeconds = 3;
        /**
         * Above this latency (ms) violation weights are halved, and latency-
         * sensitive checks skip entirely. Keeps laggy-but-honest players safe.
         */
        public int maxPingMs = 400;
        /** Violation level subtracted from every check once per minute. */
        public double violationDecayPerMinute = 2.0;
        /** Write violations/punishments to logs/sentinelac/*.jsonl. */
        public boolean logViolationsToFile = true;
        /** Log files older than this many days are deleted at server start. */
        public int logRetentionDays = 14;
        /**
         * When a player whose lifetime peak suspicion exceeds this value joins,
         * online staff are notified. Set very high to disable.
         */
        public double joinNotifyMinSuspicion = 25.0;
        /** Ticks after join during which movement/packet checks are silent. */
        public int joinGraceTicks = 100;
        /** Ticks after a teleport during which movement checks are silent. */
        public int teleportGraceTicks = 40;
    }

    /** Chat quality-of-life features. */
    public static class Chat {
        /** Enable the chat rate limiter. */
        public boolean antiSpamEnabled = true;
        /** Minimum milliseconds between two chat messages from one player. */
        public int minMessageIntervalMs = 750;
        /** Block a message identical to the previous one within the window. */
        public boolean blockDuplicateMessages = true;
        /** Duplicate detection window, in seconds. */
        public int duplicateWindowSeconds = 10;
    }

    /**
     * Client-side observer mode: while you play on any server, other players'
     * visible behaviour (movement, flight, click rate) is scored and shown on
     * a HUD overlay. Purely local — observes only what the server already
     * sends to your client, and sends nothing anywhere.
     *
     * <p>Client data about other players is limited and interpolated, so
     * these are heuristic indicators ("suspicion"), not proof. Thresholds are
     * deliberately generous because other players' potion effects are not
     * visible to your client.</p>
     */
    public static class Client {
        /** Master switch for observing other players. */
        public boolean observerEnabled = true;
        /** Show the HUD overlay (toggle in game with the HUD key, default H). */
        public boolean hudEnabled = true;
        /** Also print local chat alerts when someone crosses alertSuspicion. */
        public boolean chatAlerts = true;
        public int hudMaxEntries = 8;
        /** Floating "hacking / not hacking" labels above visible players. */
        public boolean nametagsEnabled = true;
        /** Maximum distance (blocks) at which the floating labels render. */
        public double nametagRange = 48.0;
        /** Suspicion score at which chat alerts fire and labels turn red. */
        public double alertSuspicion = 6.0;
        /** Suspicion subtracted per second, so old flags fade out. */
        public double suspicionDecayPerSecond = 0.15;
        /** Rolling-average horizontal speed (blocks/tick) considered impossible. */
        public double maxAverageSpeed = 0.62;
        /** Blocks risen since leaving ground considered impossible. */
        public double maxRise = 8.0;
        /** Airborne ticks before hovering can be considered. */
        public int hoverMinAirTicks = 25;
        /** Near-motionless airborne ticks that count as hovering. */
        public int hoverTicks = 20;
        /** Arm-swing rate above this (swings/second) is flagged as clicker. */
        public double maxSwingsPerSecond = 16.0;
    }

    /**
     * Optional Discord webhook for alert/punishment notifications.
     *
     * <p><strong>Privacy note:</strong> this is the only network feature in the
     * mod. It is OFF by default, only ever talks to the URL the server owner
     * pastes here, and the URL must start with
     * {@code https://discord.com/api/webhooks/} to be accepted.</p>
     */
    public static class Webhook {
        public boolean enabled = false;
        public String url = "";
        public boolean sendAlerts = true;
        public boolean sendPunishments = true;
        /** Minimum milliseconds between webhook messages (rate limit guard). */
        public int minIntervalMs = 2000;
    }
}
