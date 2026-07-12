package dev.sentinelac.util;

import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Chat text helpers. Like {@link PlayerUtil}, this centralizes the text-API
 * calls that changed shape in recent Minecraft versions (ClickEvent/HoverEvent
 * became records in 1.21.5+), so version bumps are a one-file fix.
 */
public final class TextUtil {

    private TextUtil() {
    }

    /** {@code [Sentinel] } chat prefix. */
    public static MutableText prefix() {
        return Text.literal("[").formatted(Formatting.DARK_GRAY)
                .append(Text.literal("Sentinel").formatted(Formatting.GOLD))
                .append(Text.literal("] ").formatted(Formatting.DARK_GRAY));
    }

    public static MutableText info(String message) {
        return prefix().append(Text.literal(message).formatted(Formatting.GRAY));
    }

    public static MutableText success(String message) {
        return prefix().append(Text.literal(message).formatted(Formatting.GREEN));
    }

    public static MutableText error(String message) {
        return prefix().append(Text.literal(message).formatted(Formatting.RED));
    }

    /** A colored, clickable piece of text that runs a command when clicked. */
    public static MutableText clickable(String label, Formatting color, String command, String hover) {
        return Text.literal(label).styled(style -> style
                .withColor(color)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Text.literal(hover))));
    }

    /** Plain text with a hover tooltip. */
    public static MutableText hoverable(String label, Formatting color, String hover) {
        return Text.literal(label).styled(style -> style
                .withColor(color)
                .withHoverEvent(new HoverEvent.ShowText(Text.literal(hover))));
    }
}
