package dev.sentinelac.chat;

import dev.sentinelac.SentinelAC;
import dev.sentinelac.config.SentinelConfig;
import dev.sentinelac.core.PlayerData;
import dev.sentinelac.util.TextUtil;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Chat quality-of-life: rate limiting and duplicate suppression.
 * Blocked messages are dropped server-side and the sender gets a gentle
 * notice; staff (alert permission) are never limited.
 */
public final class ChatGuard {

    /**
     * @return true if the message may be broadcast.
     */
    public boolean allowChat(ServerPlayerEntity sender, String content) {
        SentinelAC ac = SentinelAC.get();
        SentinelConfig.Chat cfg = ac.config().chat;
        ac.stats().onChat(sender);

        if (!cfg.antiSpamEnabled
                || sender.hasPermissionLevel(ac.config().general.alertPermissionLevel)) {
            return true;
        }

        PlayerData data = ac.players().get(sender);
        long now = System.currentTimeMillis();

        if (now - data.lastChatMs < cfg.minMessageIntervalMs) {
            sender.sendMessage(TextUtil.error("Please slow down."), true);
            ac.eventLogger().log("chat-blocked", data.name, null, -1, "rate limit");
            return false;
        }
        if (cfg.blockDuplicateMessages
                && content.equalsIgnoreCase(data.lastChatMessage)
                && now - data.lastChatMs < cfg.duplicateWindowSeconds * 1000L) {
            sender.sendMessage(TextUtil.error("Please don't repeat yourself."), true);
            ac.eventLogger().log("chat-blocked", data.name, null, -1, "duplicate");
            return false;
        }

        data.lastChatMs = now;
        data.lastChatMessage = content;
        return true;
    }
}
