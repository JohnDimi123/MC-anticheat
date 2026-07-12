package dev.sentinelac;

import dev.sentinelac.chat.ChatGuard;
import dev.sentinelac.command.AntiCheatCommand;
import dev.sentinelac.config.ConfigManager;
import dev.sentinelac.config.SentinelConfig;
import dev.sentinelac.core.CheckManager;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.core.PlayerDataManager;
import dev.sentinelac.core.ViolationManager;
import dev.sentinelac.stats.StatsManager;
import dev.sentinelac.util.EventLogger;
import dev.sentinelac.util.TextUtil;
import dev.sentinelac.util.TpsTracker;
import dev.sentinelac.util.WebhookNotifier;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

/**
 * SentinelAC — a server-side anti-cheat and administration suite for Fabric.
 *
 * <p>Entry point: constructs the managers, loads the configuration, and
 * registers every Fabric event the mod listens to. All detection work happens
 * on the server thread; the only background activity is the (opt-in) Discord
 * webhook HTTP client.</p>
 *
 * <p>The mod runs on dedicated servers and in singleplayer (integrated
 * server) alike; it contains no client-side rendering code.</p>
 */
public final class SentinelAC implements ModInitializer {

    public static final String MOD_ID = "sentinelac";
    public static final Logger LOGGER = LoggerFactory.getLogger("SentinelAC");

    private static SentinelAC instance;

    private final ConfigManager configManager = new ConfigManager();
    private final PlayerDataManager players = new PlayerDataManager();
    private final CheckManager checks = new CheckManager();
    private final ViolationManager violations = new ViolationManager();
    private final StatsManager stats = new StatsManager();
    private final TpsTracker tps = new TpsTracker();
    private final EventLogger eventLogger = new EventLogger();
    private final WebhookNotifier webhook = new WebhookNotifier();
    private final ChatGuard chatGuard = new ChatGuard();

    private MinecraftServer server;
    private long tick;

    public static SentinelAC get() {
        return instance;
    }

    // ---- Accessors used across the mod --------------------------------

    public SentinelConfig config() {
        return configManager.config();
    }

    public ConfigManager configs() {
        return configManager;
    }

    public PlayerDataManager players() {
        return players;
    }

    public CheckManager checks() {
        return checks;
    }

    public ViolationManager violations() {
        return violations;
    }

    public StatsManager stats() {
        return stats;
    }

    public TpsTracker tps() {
        return tps;
    }

    public EventLogger eventLogger() {
        return eventLogger;
    }

    public WebhookNotifier webhook() {
        return webhook;
    }

    public MinecraftServer server() {
        return server;
    }

    // --------------------------------------------------------------------

    @Override
    public void onInitialize() {
        instance = this;
        configManager.load();
        checks.bindConfig(configManager);
        registerLifecycleEvents();
        registerPlayerEvents();
        registerInteractionEvents();
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> AntiCheatCommand.register(dispatcher));
        LOGGER.info("SentinelAC initialized — {} checks registered", checks.all().size());
    }

    private void registerLifecycleEvents() {
        ServerLifecycleEvents.SERVER_STARTING.register(startingServer -> {
            this.server = startingServer;
            eventLogger.init(FabricLoader.getInstance().getGameDir(),
                    config().general.logViolationsToFile, config().general.logRetentionDays);
            stats.load(configManager.configDir());
            eventLogger.log("server-start", null, null, -1, null);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(stoppingServer -> {
            stats.save();
            eventLogger.log("server-stop", null, null, -1, null);
            eventLogger.close();
        });

        ServerTickEvents.START_SERVER_TICK.register(s -> tps.onTickStart());

        ServerTickEvents.END_SERVER_TICK.register(s -> {
            tick++;
            for (ServerPlayerEntity player : s.getPlayerManager().getPlayerList()) {
                try {
                    PlayerData data = players.get(player);
                    checks.tickPlayer(player, data, tick);
                    stats.onTick(player, data);
                } catch (Exception e) {
                    // One player's bad state must never break the tick loop.
                    LOGGER.error("Error ticking checks for {}", player.getGameProfile().getName(), e);
                }
            }
            violations.tickDecay(tick);
            stats.maybeSave(tick);
            tps.onTickEnd();
        });
    }

    private void registerPlayerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, joinedServer) -> {
            ServerPlayerEntity player = handler.player;
            PlayerData data = players.get(player);
            data.name = player.getGameProfile().getName();
            stats.onJoin(player);
            eventLogger.log("join", data.name, null, -1, null);

            // Notify staff when a previously flagged player returns.
            double peak = stats.get(player.getUuid()).maxSuspicion;
            if (peak >= config().general.joinNotifyMinSuspicion) {
                violations.broadcastToStaff(joinedServer, TextUtil.prefix()
                        .append(Text.literal(data.name).formatted(Formatting.YELLOW))
                        .append(Text.literal(String.format(Locale.ROOT,
                                        " joined (previous peak suspicion %.1f)", peak))
                                .formatted(Formatting.GRAY)), true);
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, disconnectedServer) -> {
            eventLogger.log("leave", handler.player.getGameProfile().getName(), null, -1, null);
            stats.save();
            players.remove(handler.player.getUuid());
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayerEntity victim) {
                ServerPlayerEntity killer =
                        damageSource.getAttacker() instanceof ServerPlayerEntity k ? k : null;
                stats.onDeath(victim, killer);
            }
        });

        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) ->
                chatGuard.allowChat(sender, message.getContent().getString()));
    }

    private void registerInteractionEvents() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity serverPlayer) {
                try {
                    checks.onAttackEntity(serverPlayer, entity);
                } catch (Exception e) {
                    LOGGER.error("Error in attack-entity checks", e);
                }
            }
            return ActionResult.PASS;
        });

        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity serverPlayer) {
                checks.onStartDigging(serverPlayer, pos);
            }
            return ActionResult.PASS;
        });

        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity serverPlayer) {
                try {
                    return checks.onBreakBlock(world, serverPlayer, pos, state);
                } catch (Exception e) {
                    LOGGER.error("Error in break-block checks", e);
                }
            }
            return true;
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity serverPlayer) {
                stats.onBlockBroken(serverPlayer);
            }
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity serverPlayer) {
                try {
                    checks.onUseBlock(serverPlayer, hand, hitResult);
                    if (player.getStackInHand(hand).getItem() instanceof net.minecraft.item.BlockItem) {
                        stats.onBlockPlaced(serverPlayer);
                    }
                } catch (Exception e) {
                    LOGGER.error("Error in use-block checks", e);
                }
            }
            return ActionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity serverPlayer) {
                checks.onUseItem(serverPlayer, hand);
            }
            return ActionResult.PASS;
        });
    }
}
