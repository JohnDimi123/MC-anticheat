package dev.sentinelac.client;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.config.SentinelConfig;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.Locale;

/**
 * Renders a floating status label above every visible player:
 * their username plus "not hacking" (green) or "HACKING" (red, with the last
 * reason) based on the observer's suspicion score.
 *
 * <p>The label is a camera-facing billboard drawn just above the vanilla
 * nametag, using the same see-through text style so it is readable through
 * walls at short range, exactly like vanilla nametags. Only players inside
 * render distance exist on the client, so labels naturally cover the players
 * you can see.</p>
 */
public final class NametagRenderer {

    /** Vanilla nametag glyph scale. */
    private static final float LABEL_SCALE = 0.025F;
    /** Full-bright lightmap coordinate, same as vanilla nametags. */
    private static final int FULL_BRIGHT = 0xF000F0;
    /** Vanilla nametag background: black at 25% opacity. */
    private static final int BACKGROUND = 0x40000000;

    private NametagRenderer() {
    }

    public static void render(WorldRenderContext context, ObserverManager observer) {
        MinecraftClient client = MinecraftClient.getInstance();
        SentinelConfig.Client cfg = SentinelAC.get().config().client;
        if (!cfg.nametagsEnabled || !cfg.observerEnabled
                || client.world == null || client.player == null || client.options.hudHidden) {
            return;
        }
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (matrices == null || consumers == null) {
            return;
        }

        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        float tickProgress = context.tickCounter().getTickProgress(false);
        TextRenderer font = client.textRenderer;
        double maxRangeSq = cfg.nametagRange * cfg.nametagRange;

        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (player == client.player || player.isSpectator()) {
                continue;
            }
            if (player.squaredDistanceTo(cameraPos.x, cameraPos.y, cameraPos.z) > maxRangeSq) {
                continue;
            }

            Text label = buildLabel(player, observer, cfg);
            Vec3d pos = player.getLerpedPos(tickProgress)
                    .add(0, player.getHeight() + 0.85, 0);

            matrices.push();
            matrices.translate(pos.x - cameraPos.x, pos.y - cameraPos.y, pos.z - cameraPos.z);
            matrices.multiply(camera.getRotation());
            matrices.scale(LABEL_SCALE, -LABEL_SCALE, LABEL_SCALE);

            Matrix4f matrix = matrices.peek().getPositionMatrix();
            float x = -font.getWidth(label) / 2.0F;
            font.draw(label, x, 0, 0xFFFFFFFF, false, matrix, consumers,
                    TextRenderer.TextLayerType.SEE_THROUGH, BACKGROUND, FULL_BRIGHT);

            matrices.pop();
        }
    }

    private static Text buildLabel(AbstractClientPlayerEntity player,
                                   ObserverManager observer, SentinelConfig.Client cfg) {
        String name = player.getGameProfile().getName();
        ObservedPlayer data = observer.get(player.getUuid());
        boolean hacking = data != null && data.suspicion >= cfg.alertSuspicion;

        if (hacking) {
            String reason = data.lastReason.isEmpty() ? "" : " · " + data.lastReason;
            return Text.literal(name + " ").formatted(Formatting.WHITE)
                    .append(Text.literal(String.format(Locale.ROOT, "HACKING (%.1f)%s",
                            data.suspicion, reason)).formatted(Formatting.RED, Formatting.BOLD));
        }
        // A mid-range score shows as "checking..." so a player climbing toward
        // the threshold is visibly under scrutiny rather than "not hacking".
        if (data != null && data.suspicion >= cfg.alertSuspicion * 0.5) {
            return Text.literal(name + " ").formatted(Formatting.WHITE)
                    .append(Text.literal(String.format(Locale.ROOT, "suspicious (%.1f)",
                            data.suspicion)).formatted(Formatting.YELLOW));
        }
        return Text.literal(name + " ").formatted(Formatting.WHITE)
                .append(Text.literal("not hacking").formatted(Formatting.GREEN));
    }
}
