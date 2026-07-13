package dev.sentinelac.client;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.util.TextUtil;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * Client entry point: registers the observer tick, the HUD overlay and the
 * HUD toggle keybind. Loaded only on clients — dedicated servers never touch
 * this class.
 */
public final class SentinelACClient implements ClientModInitializer {

    private final ObserverManager observer = new ObserverManager();
    private KeyBinding toggleHudKey;
    private long lastErrorLogMs;

    @Override
    public void onInitializeClient() {
        toggleHudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.sentinelac.toggleHud",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                "key.categories.misc"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleHudKey.wasPressed()) {
                SentinelHud.visible = !SentinelHud.visible;
                if (client.player != null) {
                    client.player.sendMessage(TextUtil.info(
                            "Observer HUD " + (SentinelHud.visible ? "shown" : "hidden") + "."), true);
                }
            }
            try {
                observer.tick(client);
            } catch (Exception e) {
                logRateLimited("observer tick", e);
            }
        });

        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            try {
                SentinelHud.render(context, MinecraftClient.getInstance(), observer);
            } catch (Exception e) {
                logRateLimited("HUD render", e);
            }
        });

        // Floating "hacking / not hacking" labels above visible players.
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            try {
                NametagRenderer.render(context, observer);
            } catch (Exception e) {
                logRateLimited("nametag render", e);
            }
        });

        SentinelAC.LOGGER.info("SentinelAC client observer initialized");
    }

    /** A rendering/tick bug must never spam the log at 60 fps. */
    private void logRateLimited(String where, Exception e) {
        long now = System.currentTimeMillis();
        if (now - lastErrorLogMs > 10_000) {
            lastErrorLogMs = now;
            SentinelAC.LOGGER.error("Error in client {}", where, e);
        }
    }
}
