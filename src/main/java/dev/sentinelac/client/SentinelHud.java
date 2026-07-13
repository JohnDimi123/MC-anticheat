package dev.sentinelac.client;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.config.SentinelConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.List;
import java.util.Locale;

/**
 * The observer HUD: a small translucent panel in the top-right corner listing
 * the most suspicious nearby players. Toggled with the HUD keybind
 * (default H) or {@code client.hudEnabled} in the config.
 */
public final class SentinelHud {

    /** Runtime toggle flipped by the keybind. */
    public static boolean visible = true;

    private static final int PADDING = 4;
    private static final int LINE_HEIGHT = 10;

    private SentinelHud() {
    }

    public static void render(DrawContext context, MinecraftClient client, ObserverManager observer) {
        SentinelConfig.Client cfg = SentinelAC.get().config().client;
        if (!visible || !cfg.hudEnabled || !cfg.observerEnabled
                || client.world == null || client.options.hudHidden) {
            return;
        }

        List<ObservedPlayer> suspects = observer.topSuspects(cfg.hudMaxEntries);
        TextRenderer font = client.textRenderer;

        String title = "SentinelAC — watching " + observer.trackedCount() + " players";
        int width = font.getWidth(title);
        for (ObservedPlayer suspect : suspects) {
            width = Math.max(width, font.getWidth(line(suspect)));
        }
        if (suspects.isEmpty()) {
            width = Math.max(width, font.getWidth("no suspicious activity"));
        }
        width += PADDING * 2;
        int height = PADDING * 2 + LINE_HEIGHT * (1 + Math.max(1, suspects.size()));

        int x = context.getScaledWindowWidth() - width - 4;
        int y = 4;
        context.fill(x, y, x + width, y + height, 0x90000000);

        int textY = y + PADDING;
        context.drawTextWithShadow(font, title, x + PADDING, textY, 0xFFFFC800);
        textY += LINE_HEIGHT;

        if (suspects.isEmpty()) {
            context.drawTextWithShadow(font, "no suspicious activity", x + PADDING, textY, 0xFF9E9E9E);
            return;
        }
        for (ObservedPlayer suspect : suspects) {
            int color = suspect.suspicion >= 10 ? 0xFFFF5555
                    : suspect.suspicion >= 5 ? 0xFFFFAA00
                    : 0xFFBDBDBD;
            context.drawTextWithShadow(font, line(suspect), x + PADDING, textY, color);
            textY += LINE_HEIGHT;
        }
    }

    private static String line(ObservedPlayer suspect) {
        return String.format(Locale.ROOT, "%s  %.1f  %s",
                suspect.name, suspect.suspicion, suspect.lastReason);
    }
}
