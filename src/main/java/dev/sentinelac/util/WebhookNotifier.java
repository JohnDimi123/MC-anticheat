package dev.sentinelac.util;

import com.google.gson.JsonObject;
import dev.sentinelac.SentinelAC;
import dev.sentinelac.config.SentinelConfig;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Optional Discord webhook notifications.
 *
 * <p><strong>Transparency:</strong> this is the mod's only outbound network
 * code. It is disabled by default, sends only the alert text the server owner
 * already sees in chat, and refuses any URL that is not a Discord webhook
 * endpoint — so it cannot be repurposed to exfiltrate data elsewhere. Requests
 * are fire-and-forget on the JVM's async HTTP executor and never block the
 * server thread.</p>
 */
public final class WebhookNotifier {

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final AtomicLong lastSentMs = new AtomicLong(0);

    /** Only genuine Discord webhook endpoints are accepted. */
    private static boolean isAllowedUrl(String url) {
        return url != null
                && (url.startsWith("https://discord.com/api/webhooks/")
                || url.startsWith("https://discordapp.com/api/webhooks/"));
    }

    /**
     * Sends a plain-text message if the webhook is enabled, the URL is valid,
     * and the rate limit window has elapsed. Silently drops otherwise.
     */
    public void send(SentinelConfig.Webhook cfg, String message) {
        if (!cfg.enabled || !isAllowedUrl(cfg.url)) {
            return;
        }
        long now = System.currentTimeMillis();
        long last = lastSentMs.get();
        if (now - last < cfg.minIntervalMs || !lastSentMs.compareAndSet(last, now)) {
            return; // rate-limited; drop rather than queue unboundedly
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("content", message.length() > 1900 ? message.substring(0, 1900) : message);

        HttpRequest request = HttpRequest.newBuilder(URI.create(cfg.url))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                .build();

        client.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .exceptionally(e -> {
                    SentinelAC.LOGGER.warn("Webhook delivery failed: {}", e.getMessage());
                    return null;
                });
    }
}
