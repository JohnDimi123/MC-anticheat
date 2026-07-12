package dev.sentinelac.config;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-check configuration. One instance of this exists in the config file for
 * every registered check, keyed by the lower-case check name.
 *
 * <p>All fields are user-editable in {@code config/sentinelac/config.json}:</p>
 * <ul>
 *   <li>{@code enabled}      – master switch for the check.</li>
 *   <li>{@code alertVl}      – violation level at which staff alerts start firing.</li>
 *   <li>{@code punishVl}     – violation level at which the punishment runs
 *                              ({@code 0} disables automatic punishment).</li>
 *   <li>{@code punishment}   – one of {@code none}, {@code kick}, {@code ban},
 *                              {@code command}.</li>
 *   <li>{@code punishCommand}– console command template used when
 *                              {@code punishment = "command"}. Placeholders:
 *                              {@code %player%}, {@code %check%}, {@code %vl%}.</li>
 *   <li>{@code options}      – check-specific numeric tuning knobs. Missing keys
 *                              fall back to the check's built-in defaults and are
 *                              written out on first save so the file is
 *                              self-documenting.</li>
 * </ul>
 */
public class CheckConfig {
    public boolean enabled = true;
    public double alertVl = 5.0;
    public double punishVl = 0.0;
    public String punishment = "none";
    public String punishCommand = "";
    public Map<String, Double> options = new LinkedHashMap<>();
}
