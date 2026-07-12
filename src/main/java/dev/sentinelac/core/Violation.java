package dev.sentinelac.core;

/**
 * Immutable record of a single violation, kept in a bounded in-memory ring
 * buffer for the {@code /anticheat history} command. The durable copy goes to
 * the JSONL event log.
 */
public record Violation(long timeMs, String player, String check, double vl, String detail) {
}
