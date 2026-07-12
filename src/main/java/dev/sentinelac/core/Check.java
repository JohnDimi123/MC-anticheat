package dev.sentinelac.core;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.config.CheckConfig;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Base class for all detections.
 *
 * <p>Checks are stateless singletons: all per-player working state lives in
 * {@link PlayerData}. A check declares its tunable options and default
 * thresholds in its constructor; {@link CheckManager} then binds it to the
 * matching {@link CheckConfig} entry (creating/merging it in the config file),
 * so every knob is user-visible without any hand-written config schema.</p>
 *
 * <p>To add a new check: extend this class, declare options with
 * {@link #option}, override {@link #onTick} or hook an event through
 * {@code CheckManager}, and register it in {@code CheckManager}'s
 * constructor. Nothing else is required.</p>
 */
public abstract class Check {

    private final String name;
    private final String category;
    private final String description;
    private final double defaultAlertVl;
    private final double defaultPunishVl;
    private final String defaultPunishment;
    private final Map<String, Double> defaultOptions = new LinkedHashMap<>();

    private CheckConfig config;

    protected Check(String name, String category, String description,
                    double defaultAlertVl, double defaultPunishVl, String defaultPunishment) {
        this.name = name;
        this.category = category;
        this.description = description;
        this.defaultAlertVl = defaultAlertVl;
        this.defaultPunishVl = defaultPunishVl;
        this.defaultPunishment = defaultPunishment;
    }

    /** Declares a tunable numeric option and its default. Call from the constructor. */
    protected final void option(String key, double defaultValue) {
        defaultOptions.put(key, defaultValue);
    }

    /** Current value of an option (config file value, else declared default). */
    public final double opt(String key) {
        if (config != null) {
            Double v = config.options.get(key);
            if (v != null) {
                return v;
            }
        }
        Double def = defaultOptions.get(key);
        return def != null ? def : 0.0;
    }

    /** Binds this check to its config entry. Called at startup and on reload. */
    final void bindConfig(dev.sentinelac.config.ConfigManager configManager) {
        this.config = configManager.ensureCheck(
                name, defaultAlertVl, defaultPunishVl, defaultPunishment, defaultOptions);
    }

    public final boolean isEnabled() {
        return config == null || config.enabled;
    }

    public final void setEnabled(boolean enabled) {
        if (config != null) {
            config.enabled = enabled;
        }
    }

    public final CheckConfig config() {
        return config;
    }

    public final String getName() {
        return name;
    }

    public final String getCategory() {
        return category;
    }

    public final String getDescription() {
        return description;
    }

    /** Movement-style checks override this; it runs once per player per tick. */
    public void onTick(ServerPlayerEntity player, PlayerData data) {
    }

    /**
     * Records a violation. Weight is added to the player's VL for this check;
     * alerting and punishment are handled centrally by {@link ViolationManager}.
     */
    protected final void flag(ServerPlayerEntity player, PlayerData data, double weight, String detail) {
        SentinelAC instance = SentinelAC.get();
        if (instance != null) {
            instance.violations().flag(this, player, data, weight, detail);
        }
    }
}
