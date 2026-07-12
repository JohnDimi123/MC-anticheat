package dev.sentinelac.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.sentinelac.SentinelAC;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Loads, saves and hot-reloads {@link SentinelConfig}.
 *
 * <p>The config lives at {@code config/sentinelac/config.json}. A default file
 * is created on first launch. {@code /anticheat reload} re-reads it at
 * runtime.</p>
 */
public final class ConfigManager {

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private final Path configDir;
    private final Path configFile;
    private SentinelConfig config = new SentinelConfig();

    public ConfigManager() {
        this.configDir = FabricLoader.getInstance().getConfigDir().resolve("sentinelac");
        this.configFile = configDir.resolve("config.json");
    }

    public SentinelConfig config() {
        return config;
    }

    public Path configDir() {
        return configDir;
    }

    /** Reads the config file, creating it with defaults if absent. */
    public synchronized void load() {
        try {
            Files.createDirectories(configDir);
            if (Files.exists(configFile)) {
                try (Reader reader = Files.newBufferedReader(configFile)) {
                    SentinelConfig loaded = GSON.fromJson(reader, SentinelConfig.class);
                    if (loaded != null) {
                        this.config = loaded;
                    }
                }
            }
        } catch (Exception e) {
            SentinelAC.LOGGER.error("Failed to read config, using defaults", e);
            this.config = new SentinelConfig();
        }
        save();
    }

    /** Writes the current (possibly default-merged) config back to disk. */
    public synchronized void save() {
        try {
            Files.createDirectories(configDir);
            try (Writer writer = Files.newBufferedWriter(configFile)) {
                GSON.toJson(config, writer);
            }
        } catch (IOException e) {
            SentinelAC.LOGGER.error("Failed to save config", e);
        }
    }

    /**
     * Ensures a {@link CheckConfig} entry exists for the given check and that
     * it contains every option key the check understands. Called once per
     * check at startup and again on reload, which keeps the config file
     * self-documenting even across mod updates that add new options.
     *
     * @return the (possibly newly created) config entry for the check.
     */
    public synchronized CheckConfig ensureCheck(String name,
                                                double defaultAlertVl,
                                                double defaultPunishVl,
                                                String defaultPunishment,
                                                Map<String, Double> defaultOptions) {
        String key = name.toLowerCase();
        CheckConfig entry = config.checks.get(key);
        if (entry == null) {
            entry = new CheckConfig();
            entry.alertVl = defaultAlertVl;
            entry.punishVl = defaultPunishVl;
            entry.punishment = defaultPunishment;
            config.checks.put(key, entry);
        }
        for (Map.Entry<String, Double> def : defaultOptions.entrySet()) {
            entry.options.putIfAbsent(def.getKey(), def.getValue());
        }
        return entry;
    }
}
