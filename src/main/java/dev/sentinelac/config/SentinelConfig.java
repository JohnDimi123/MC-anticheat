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
