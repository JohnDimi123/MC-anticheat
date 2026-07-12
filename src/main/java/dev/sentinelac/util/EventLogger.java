package dev.sentinelac.util;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.sentinelac.SentinelAC;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Append-only event log. One JSON object per line ("JSON Lines"), one file per
 * day, written to {@code logs/sentinelac/}. Old files are pruned at server
 * start according to {@code general.logRetentionDays}.
 *
 * <p>Everything stays on the local disk — nothing is ever transmitted.</p>
 */
public final class EventLogger {

    private static final Gson GSON = new Gson();
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final Object lock = new Object();
    private Path directory;
    private LocalDate openDate;
    private BufferedWriter writer;
    private boolean enabled = true;

    public void init(Path gameDir, boolean enabled, int retentionDays) {
        synchronized (lock) {
            this.enabled = enabled;
            this.directory = gameDir.resolve("logs").resolve("sentinelac");
            try {
                Files.createDirectories(directory);
                prune(retentionDays);
            } catch (IOException e) {
                SentinelAC.LOGGER.error("Could not create log directory", e);
                this.enabled = false;
            }
        }
    }

    /** Logs a generic event. Fields: time, type + supplied key/values. */
    public void log(String type, String player, String check, double vl, String detail) {
        if (!enabled) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("time", System.currentTimeMillis());
        json.addProperty("type", type);
        if (player != null) {
            json.addProperty("player", player);
        }
        if (check != null) {
            json.addProperty("check", check);
        }
        if (vl >= 0) {
            json.addProperty("vl", Math.round(vl * 10.0) / 10.0);
        }
        if (detail != null) {
            json.addProperty("detail", detail);
        }
        write(GSON.toJson(json));
    }

    private void write(String line) {
        synchronized (lock) {
            try {
                LocalDate today = LocalDate.now();
                if (writer == null || !today.equals(openDate)) {
                    close();
                    openDate = today;
                    Path file = directory.resolve("sentinel-" + DATE.format(today) + ".jsonl");
                    writer = Files.newBufferedWriter(file,
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                }
                writer.write(line);
                writer.newLine();
                writer.flush();
            } catch (IOException e) {
                SentinelAC.LOGGER.error("Failed to write event log", e);
            }
        }
    }

    /** Deletes log files older than {@code retentionDays}. */
    private void prune(int retentionDays) {
        if (retentionDays <= 0) {
            return;
        }
        long cutoff = System.currentTimeMillis() - retentionDays * 86_400_000L;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "sentinel-*.jsonl")) {
            for (Path file : stream) {
                if (Files.getLastModifiedTime(file).toMillis() < cutoff) {
                    Files.deleteIfExists(file);
                }
            }
        } catch (IOException e) {
            SentinelAC.LOGGER.warn("Could not prune old log files", e);
        }
    }

    public void close() {
        synchronized (lock) {
            if (writer != null) {
                try {
                    writer.close();
                } catch (IOException ignored) {
                }
                writer = null;
            }
        }
    }
}
