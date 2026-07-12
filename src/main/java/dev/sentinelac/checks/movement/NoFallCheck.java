package dev.sentinelac.checks.movement;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Locale;

/**
 * Detects NoFall cheats, which work by claiming {@code onGround = true} in
 * movement packets to make the server reset fall distance.
 *
 * <p>Method: cross-check the client's claimed ground flag against the
 * server's own collision query. Claiming ground while demonstrably mid-air is
 * exactly the NoFall packet signature. A buffer absorbs the occasional
 * desync tick at chunk borders or during lag.</p>
 */
public final class NoFallCheck extends Check {

    public NoFallCheck() {
        super("NoFall", "movement",
                "Claiming to be on the ground while mid-air to negate fall damage",
                4, 0, "none");
        option("min-air-ticks", 3);   // ignore claims in the first ticks of a fall
        option("buffer", 4.0);        // spoofed ticks tolerated before flagging
        option("buffer-decay", 0.25);
    }

    @Override
    public void onTick(ServerPlayerEntity player, PlayerData data) {
        if (!isEnabled() || data.movementExempt(player, SentinelAC.get().config())) {
            return;
        }
        if (data.liquidTicks > 0 || data.climbTicks > 0 || data.glideTicks > 0
                || data.bounceTicks > 0 || data.pushTicks > 0) {
            return;
        }

        boolean spoofed = data.claimedGround
                && !data.hasGroundBelow
                && data.airTicks > opt("min-air-ticks");

        if (spoofed) {
            data.nofallBuffer += 1.0;
            if (data.nofallBuffer >= opt("buffer")) {
                flag(player, data, 2.0, String.format(Locale.ROOT,
                        "claimed ground %d ticks in the air (fall %.1f)", (int) data.nofallBuffer, data.fallAccum));
                data.nofallBuffer = 0;
            }
        } else {
            data.nofallBuffer = Math.max(0, data.nofallBuffer - opt("buffer-decay"));
        }
    }
}
