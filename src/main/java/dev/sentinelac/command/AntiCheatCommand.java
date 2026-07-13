package dev.sentinelac.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.sentinelac.SentinelAC;
import dev.sentinelac.core.Check;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.core.Violation;
import dev.sentinelac.stats.PlayerStats;
import dev.sentinelac.util.PlayerUtil;
import dev.sentinelac.util.TextUtil;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * The {@code /anticheat} command tree (alias {@code /ac}): alerts toggle,
 * status, reload, player inspection, exemptions, check management, history,
 * statistics, staff mode, spectate and staff chat.
 *
 * <p>The whole tree is permission-gated by
 * {@code general.commandPermissionLevel}. The "GUI" is a clickable chat menu
 * so the mod works from a dedicated-server console world without any
 * client-side code.</p>
 */
public final class AntiCheatCommand {

    private static final SuggestionProvider<ServerCommandSource> CHECK_NAMES =
            (context, builder) -> CommandSource.suggestMatching(
                    SentinelAC.get().checks().all().stream().map(Check::getName).toList(), builder);

    private AntiCheatCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(build("anticheat"));
        dispatcher.register(build("ac"));
    }

    /**
     * Ops (configured permission level) and the singleplayer/LAN world owner
     * may use the command — the latter so the mod is usable in your own world
     * without enabling cheats.
     */
    private static boolean hasAccess(ServerCommandSource source) {
        if (source.hasPermissionLevel(SentinelAC.get().config().general.commandPermissionLevel)) {
            return true;
        }
        ServerPlayerEntity player = source.getPlayer();
        return player != null && source.getServer().isHost(player.getGameProfile());
    }

    private static LiteralArgumentBuilder<ServerCommandSource> build(String name) {
        return literal(name)
                .requires(AntiCheatCommand::hasAccess)
                .executes(AntiCheatCommand::gui)
                .then(literal("gui").executes(AntiCheatCommand::gui))
                .then(literal("alerts").executes(AntiCheatCommand::toggleAlerts))
                .then(literal("status").executes(AntiCheatCommand::status))
                .then(literal("tps").executes(AntiCheatCommand::tps))
                .then(literal("reload").executes(AntiCheatCommand::reload))
                .then(literal("player").then(argument("target", EntityArgumentType.player())
                        .executes(AntiCheatCommand::playerReport)))
                .then(literal("reset").then(argument("target", EntityArgumentType.player())
                        .executes(AntiCheatCommand::resetPlayer)))
                .then(literal("exempt").then(argument("target", EntityArgumentType.player())
                        .then(argument("minutes", IntegerArgumentType.integer(1, 1440))
                                .executes(AntiCheatCommand::exempt))))
                .then(literal("unexempt").then(argument("target", EntityArgumentType.player())
                        .executes(AntiCheatCommand::unexempt)))
                .then(literal("checks").executes(AntiCheatCommand::listChecks))
                .then(literal("check").then(argument("name", StringArgumentType.word()).suggests(CHECK_NAMES)
                        .executes(AntiCheatCommand::checkInfo)
                        .then(literal("enable").executes(ctx -> setCheckEnabled(ctx, true)))
                        .then(literal("disable").executes(ctx -> setCheckEnabled(ctx, false)))))
                .then(literal("history")
                        .executes(ctx -> history(ctx, null))
                        .then(argument("player", StringArgumentType.word())
                                .executes(ctx -> history(ctx, StringArgumentType.getString(ctx, "player")))))
                .then(literal("stats").then(argument("player", StringArgumentType.word())
                        .executes(AntiCheatCommand::stats)))
                .then(literal("staff").executes(AntiCheatCommand::toggleStaffMode))
                .then(literal("spectate").then(argument("target", EntityArgumentType.player())
                        .executes(AntiCheatCommand::spectate)))
                .then(literal("unspectate").executes(AntiCheatCommand::unspectate))
                .then(literal("sc").then(argument("message", StringArgumentType.greedyString())
                        .executes(AntiCheatCommand::staffChat)));
    }

    // ------------------------------------------------------------------

    private static int gui(CommandContext<ServerCommandSource> ctx) {
        ServerCommandSource source = ctx.getSource();
        source.sendFeedback(() -> TextUtil.prefix()
                .append(Text.literal("SentinelAC ").formatted(Formatting.GOLD))
                .append(Text.literal("— click an action:").formatted(Formatting.GRAY)), false);
        source.sendFeedback(() -> menuRow(
                new String[]{"Status", "/anticheat status", "Overview of the anti-cheat"},
                new String[]{"TPS", "/anticheat tps", "Server performance"},
                new String[]{"Checks", "/anticheat checks", "List all checks"}), false);
        source.sendFeedback(() -> menuRow(
                new String[]{"Alerts", "/anticheat alerts", "Toggle your alerts"},
                new String[]{"History", "/anticheat history", "Recent violations"},
                new String[]{"Staff mode", "/anticheat staff", "Toggle staff mode"}), false);
        source.sendFeedback(() -> menuRow(
                new String[]{"Reload", "/anticheat reload", "Reload the configuration"}), false);
        return 1;
    }

    private static MutableText menuRow(String[]... entries) {
        MutableText row = Text.literal("  ");
        for (String[] entry : entries) {
            row.append(TextUtil.clickable("[" + entry[0] + "]", Formatting.AQUA, entry[1], entry[2]))
                    .append(Text.literal(" "));
        }
        return row;
    }

    private static int toggleAlerts(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        boolean enabled = SentinelAC.get().violations().toggleAlerts(player.getUuid());
        ctx.getSource().sendFeedback(() -> enabled
                ? TextUtil.success("Alerts enabled.")
                : TextUtil.info("Alerts muted."), false);
        return 1;
    }

    private static int status(CommandContext<ServerCommandSource> ctx) {
        SentinelAC ac = SentinelAC.get();
        long enabled = ac.checks().all().stream().filter(Check::isEnabled).count();
        ctx.getSource().sendFeedback(() -> TextUtil.prefix()
                .append(Text.literal("SentinelAC ").formatted(Formatting.GOLD))
                .append(Text.literal(String.format(Locale.ROOT,
                                "| %d/%d checks enabled | %d players tracked | TPS %.1f | MSPT %.1f",
                                enabled, ac.checks().all().size(), ac.players().size(),
                                ac.tps().tps(), ac.tps().mspt()))
                        .formatted(Formatting.GRAY)), false);
        return 1;
    }

    private static int tps(CommandContext<ServerCommandSource> ctx) {
        SentinelAC ac = SentinelAC.get();
        double tps = ac.tps().tps();
        Formatting color = tps > 18 ? Formatting.GREEN : tps > 14 ? Formatting.YELLOW : Formatting.RED;
        ctx.getSource().sendFeedback(() -> TextUtil.prefix()
                .append(Text.literal(String.format(Locale.ROOT, "TPS %.1f", tps)).formatted(color))
                .append(Text.literal(String.format(Locale.ROOT, " (%.1f ms/tick)", ac.tps().mspt()))
                        .formatted(Formatting.GRAY)), false);
        return 1;
    }

    private static int reload(CommandContext<ServerCommandSource> ctx) {
        SentinelAC ac = SentinelAC.get();
        ac.configs().load();
        ac.checks().bindConfig(ac.configs());
        ctx.getSource().sendFeedback(() -> TextUtil.success("Configuration reloaded."), false);
        SentinelAC.LOGGER.info("Configuration reloaded by {}", ctx.getSource().getName());
        return 1;
    }

    private static int playerReport(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
        SentinelAC ac = SentinelAC.get();
        PlayerData data = ac.players().get(target);

        ctx.getSource().sendFeedback(() -> TextUtil.prefix()
                .append(Text.literal(data.name).formatted(Formatting.YELLOW))
                .append(Text.literal(String.format(Locale.ROOT,
                                " | ping %dms | suspicion %.1f", PlayerUtil.ping(target), data.totalViolations()))
                        .formatted(Formatting.GRAY)), false);

        if (data.violations.isEmpty()) {
            ctx.getSource().sendFeedback(() -> TextUtil.info("No active violations."), false);
        } else {
            for (Map.Entry<String, Double> entry : data.violations.entrySet()) {
                ctx.getSource().sendFeedback(() -> Text.literal("  " + entry.getKey() + ": ")
                        .formatted(Formatting.GRAY)
                        .append(Text.literal(String.format(Locale.ROOT, "%.1f", entry.getValue()))
                                .formatted(Formatting.GOLD)), false);
            }
        }
        return 1;
    }

    private static int resetPlayer(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
        PlayerData data = SentinelAC.get().players().get(target);
        data.violations.clear();
        ctx.getSource().sendFeedback(() ->
                TextUtil.success("Violations reset for " + data.name + "."), false);
        return 1;
    }

    private static int exempt(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
        int minutes = IntegerArgumentType.getInteger(ctx, "minutes");
        PlayerData data = SentinelAC.get().players().get(target);
        data.exemptUntilMs = System.currentTimeMillis() + minutes * 60_000L;
        SentinelAC.get().eventLogger().log("exempt", data.name, null, -1,
                minutes + " minutes by " + ctx.getSource().getName());
        ctx.getSource().sendFeedback(() ->
                TextUtil.success(data.name + " exempt from checks for " + minutes + " minutes."), false);
        return 1;
    }

    private static int unexempt(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
        PlayerData data = SentinelAC.get().players().get(target);
        data.exemptUntilMs = 0;
        ctx.getSource().sendFeedback(() -> TextUtil.success(data.name + " is no longer exempt."), false);
        return 1;
    }

    private static int listChecks(CommandContext<ServerCommandSource> ctx) {
        ctx.getSource().sendFeedback(() -> TextUtil.info("Registered checks:"), false);
        for (Check check : SentinelAC.get().checks().all()) {
            boolean on = check.isEnabled();
            ctx.getSource().sendFeedback(() -> Text.literal("  ")
                    .append(TextUtil.clickable(on ? "[on] " : "[off] ",
                            on ? Formatting.GREEN : Formatting.RED,
                            "/anticheat check " + check.getName() + (on ? " disable" : " enable"),
                            "Click to " + (on ? "disable" : "enable")))
                    .append(TextUtil.hoverable(check.getName(), Formatting.YELLOW, check.getDescription()))
                    .append(Text.literal(" (" + check.getCategory() + ")").formatted(Formatting.DARK_GRAY)), false);
        }
        return 1;
    }

    private static Check requireCheck(CommandContext<ServerCommandSource> ctx) {
        String name = StringArgumentType.getString(ctx, "name");
        Check check = SentinelAC.get().checks().byName(name);
        if (check == null) {
            ctx.getSource().sendError(TextUtil.error("Unknown check: " + name));
        }
        return check;
    }

    private static int checkInfo(CommandContext<ServerCommandSource> ctx) {
        Check check = requireCheck(ctx);
        if (check == null) {
            return 0;
        }
        ctx.getSource().sendFeedback(() -> TextUtil.prefix()
                .append(Text.literal(check.getName()).formatted(Formatting.YELLOW))
                .append(Text.literal(check.isEnabled() ? " [enabled] " : " [disabled] ")
                        .formatted(check.isEnabled() ? Formatting.GREEN : Formatting.RED))
                .append(Text.literal("— " + check.getDescription()).formatted(Formatting.GRAY)), false);
        ctx.getSource().sendFeedback(() -> Text.literal(String.format(Locale.ROOT,
                        "  alertVl %.1f | punishVl %.1f | punishment %s",
                        check.config().alertVl, check.config().punishVl, check.config().punishment))
                .formatted(Formatting.GRAY), false);
        return 1;
    }

    private static int setCheckEnabled(CommandContext<ServerCommandSource> ctx, boolean enabled) {
        Check check = requireCheck(ctx);
        if (check == null) {
            return 0;
        }
        check.setEnabled(enabled);
        SentinelAC.get().configs().save();
        ctx.getSource().sendFeedback(() -> TextUtil.success(
                check.getName() + (enabled ? " enabled." : " disabled.")), false);
        return 1;
    }

    private static int history(CommandContext<ServerCommandSource> ctx, String playerFilter) {
        List<Violation> entries = SentinelAC.get().violations().recentHistory(playerFilter, 10);
        if (entries.isEmpty()) {
            ctx.getSource().sendFeedback(() -> TextUtil.info("No recent violations."), false);
            return 1;
        }
        SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss");
        ctx.getSource().sendFeedback(() -> TextUtil.info("Recent violations (newest first):"), false);
        for (Violation v : entries) {
            ctx.getSource().sendFeedback(() -> Text.literal(
                            String.format(Locale.ROOT, "  [%s] %s %s VL %.1f — %s",
                                    time.format(new Date(v.timeMs())), v.player(), v.check(), v.vl(),
                                    v.detail() == null ? "" : v.detail()))
                    .formatted(Formatting.GRAY), false);
        }
        return 1;
    }

    private static int stats(CommandContext<ServerCommandSource> ctx) {
        String name = StringArgumentType.getString(ctx, "player");
        PlayerStats s = SentinelAC.get().stats().findByName(name);
        if (s == null) {
            ctx.getSource().sendError(TextUtil.error("No statistics recorded for " + name + "."));
            return 0;
        }
        long hours = s.playtimeTicks / 72_000;
        long minutes = (s.playtimeTicks / 1200) % 60;
        ctx.getSource().sendFeedback(() -> TextUtil.prefix()
                .append(Text.literal(s.lastKnownName).formatted(Formatting.YELLOW))
                .append(Text.literal(String.format(Locale.ROOT,
                                " | %d kills | %d deaths | %d joins", s.kills, s.deaths, s.joins))
                        .formatted(Formatting.GRAY)), false);
        ctx.getSource().sendFeedback(() -> Text.literal(String.format(Locale.ROOT,
                        "  playtime %dh%02dm | traveled %.0f blocks | broke %d | placed %d | peak suspicion %.1f",
                        hours, minutes, s.distanceTraveled, s.blocksBroken, s.blocksPlaced, s.maxSuspicion))
                .formatted(Formatting.GRAY), false);
        return 1;
    }

    private static int toggleStaffMode(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        PlayerData data = SentinelAC.get().players().get(player);
        data.staffMode = !data.staffMode;
        ctx.getSource().sendFeedback(() -> data.staffMode
                ? TextUtil.success("Staff mode enabled (exempt from checks, receiving alerts).")
                : TextUtil.info("Staff mode disabled."), false);
        return 1;
    }

    private static int spectate(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity staff = ctx.getSource().getPlayerOrThrow();
        ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
        if (staff == target) {
            ctx.getSource().sendError(TextUtil.error("You cannot spectate yourself."));
            return 0;
        }
        PlayerData data = SentinelAC.get().players().get(staff);
        if (!data.spectating) {
            data.spectateReturnMode = staff.interactionManager.getGameMode();
            data.spectateReturnPos = staff.getPos();
            data.spectateReturnYaw = staff.getYaw();
            data.spectateReturnPitch = staff.getPitch();
            data.spectateReturnWorld = PlayerUtil.world(staff).getRegistryKey();
            data.spectating = true;
        }
        staff.changeGameMode(GameMode.SPECTATOR);
        PlayerUtil.teleport(staff, PlayerUtil.world(target), target.getPos(),
                target.getYaw(), target.getPitch());
        ctx.getSource().sendFeedback(() -> TextUtil.success(
                "Spectating " + target.getGameProfile().getName() + ". Use /ac unspectate to return."), false);
        return 1;
    }

    private static int unspectate(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity staff = ctx.getSource().getPlayerOrThrow();
        SentinelAC ac = SentinelAC.get();
        PlayerData data = ac.players().get(staff);
        if (!data.spectating) {
            ctx.getSource().sendError(TextUtil.error("You are not spectating."));
            return 0;
        }
        ServerWorld world = data.spectateReturnWorld != null
                ? ac.server().getWorld(data.spectateReturnWorld)
                : PlayerUtil.world(staff);
        if (world == null) {
            world = PlayerUtil.world(staff);
        }
        PlayerUtil.teleport(staff, world, data.spectateReturnPos,
                data.spectateReturnYaw, data.spectateReturnPitch);
        staff.changeGameMode(data.spectateReturnMode);
        data.spectating = false;
        ctx.getSource().sendFeedback(() -> TextUtil.success("Returned to your previous position."), false);
        return 1;
    }

    private static int staffChat(CommandContext<ServerCommandSource> ctx) {
        String message = StringArgumentType.getString(ctx, "message");
        SentinelAC ac = SentinelAC.get();
        MutableText text = Text.literal("[Staff] ").formatted(Formatting.DARK_AQUA)
                .append(Text.literal(ctx.getSource().getName() + ": ").formatted(Formatting.AQUA))
                .append(Text.literal(message).formatted(Formatting.WHITE));
        ac.violations().broadcastToStaff(ac.server(), text, false);
        SentinelAC.LOGGER.info("[StaffChat] {}: {}", ctx.getSource().getName(), message);
        return 1;
    }
}
