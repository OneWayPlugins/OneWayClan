package net.onewaycraft.oneWayClan.integration;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.mineacademy.chatcontrol.api.Party;
import org.mineacademy.chatcontrol.model.Channel;
import org.mineacademy.chatcontrol.model.db.PlayerCache;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ChatControlHook {

    private ChatControlHook() {}

    private static volatile boolean registered = false;
    private static volatile boolean moderationActive = false;

    /**
     * Stores the write channel name each player had when they activated clan chat.
     * Used to detect if the player switched channels (even without ChannelJoinEvent firing).
     */
    private static final Map<UUID, String> writeChannelOnToggle = new ConcurrentHashMap<>();

    /**
     * Registers the custom Party in ChatControl's API.
     * Must be called BEFORE ChatControl loads its channels (i.e., OneWayClan must use loadbefore: [ChatControl]).
     * Only requires the ChatControl JAR on the classpath — does not need ChatControl to be enabled yet.
     */
    public static void registerParty(OneWayClan plugin) {
        ConfigManager config = plugin.getConfigManager();

        if (!config.isChatControlEnabled() || !config.isChatControlPartyEnabled()) {
            return;
        }

        // Check if ChatControl class is available on the classpath
        try {
            Class.forName("org.mineacademy.chatcontrol.api.Party");
        } catch (ClassNotFoundException e) {
            plugin.getLogger().info("ChatControl not found on classpath. Party registration skipped.");
            return;
        }

        String partyName = config.getChatControlPartyName();
        PlayerIndex playerIndex = plugin.getPlayerIndex();
        ClanCache clanCache = plugin.getClanCache();

        Party.register(partyName, (receiver, sender) -> {
            UUID senderClanId = playerIndex.getClanId(sender.getUniqueId()).orElse(null);
            UUID receiverClanId = playerIndex.getClanId(receiver.getUniqueId()).orElse(null);

            if (senderClanId == null || receiverClanId == null) {
                return false;
            }

            // Same clan
            if (senderClanId.equals(receiverClanId)) {
                return true;
            }

            // Check if receiver's clan is a chat ally of sender's clan
            return clanCache.get(senderClanId)
                    .map(clan -> clan.getChatAllies().contains(receiverClanId))
                    .orElse(false);
        });

        registered = true;
        plugin.getLogger().info("ChatControl party '" + partyName + "' registered.");
    }

    /**
     * Schedules ChatControl event listener registration for the next server tick.
     * Because OneWayClan uses loadbefore: [ChatControl], ChatControl is not yet enabled
     * during our onEnable(). We delay 1 tick so all plugins are fully loaded.
     */
    public static void registerListenersDelayed(OneWayClan plugin) {
        ConfigManager config = plugin.getConfigManager();
        if (!config.isChatControlEnabled()) {
            return;
        }

        SchedulerUtil.runGlobalDelayed(plugin, () -> {
            if (!Bukkit.getPluginManager().isPluginEnabled("ChatControl")) {
                plugin.getLogger().info("ChatControl not found. Listeners not registered.");
                return;
            }

            Bukkit.getPluginManager().registerEvents(new ChatControlListener(plugin), plugin);
            moderationActive = true;
            plugin.getLogger().info("ChatControl event listeners registered.");
        }, 1L);
    }

    /**
     * True once ChatControl is confirmed enabled and its mute/rules can be applied to clan chat.
     */
    public static boolean isModerationActive() {
        return moderationActive;
    }

    /**
     * Applies ChatControl moderation to a clan chat message: mute (unless
     * bypass-mute-on-clan-chat is on) and chat rules / anti-spam.
     *
     * @return the message to deliver (possibly rewritten by a ChatControl rule),
     *         or null if it must not be delivered
     */
    public static String moderateClanMessage(OneWayClan plugin, Player player, String message) {
        if (!moderationActive) {
            return message;
        }

        try {
            boolean muted = ChatControlModeration.isMuted(player);
            if (muted) {
                if (!plugin.getConfigManager().isChatControlBypassMuteOnClanChat()) {
                    plugin.getMessageManager().send(player, "clan.chat.muted");
                    return null;
                }
                // Muted but allowed in clan chat: skip ChatControl's own checks, which
                // would block the message because of the mute.
                return message;
            }
            return ChatControlModeration.filter(player, message);
        } catch (Throwable t) {
            // Never let an integration problem break clan chat
            plugin.getLogger().fine("ChatControl moderation failed: " + t);
            return message;
        }
    }

    /**
     * Captures the player's current write channel name when they activate clan chat.
     * This snapshot is later compared to detect if the player switched channels.
     */
    public static void snapshotWriteChannel(Player player) {
        if (!registered) {
            return;
        }

        try {
            if (!PlayerCache.isCached(player)) {
                return;
            }

            PlayerCache cache = PlayerCache.fromCached(player);
            Channel ch = cache.getWriteChannel();
            if (ch != null) {
                writeChannelOnToggle.put(player.getUniqueId(), ch.getName());
            }
        } catch (Exception e) {
            // Ignore — snapshot is best-effort
        }
    }

    /**
     * Removes the stored snapshot when the player deactivates clan chat.
     */
    public static void clearWriteChannelSnapshot(UUID playerUuid) {
        writeChannelOnToggle.remove(playerUuid);
    }

    /**
     * Checks if the player's current write channel differs from the one they had
     * when they activated clan chat.
     * Returns true if the channel changed — meaning they switched channels and
     * clan chat should be deactivated.
     */
    public static boolean hasWriteChannelChanged(Player player) {
        if (!registered) {
            return false;
        }

        String snapshotName = writeChannelOnToggle.get(player.getUniqueId());
        if (snapshotName == null) {
            // No snapshot — ChatControl wasn't active or player wasn't cached. Don't interfere.
            return false;
        }

        try {
            if (!PlayerCache.isCached(player)) {
                return false;
            }

            PlayerCache cache = PlayerCache.fromCached(player);
            Channel current = cache.getWriteChannel();
            if (current == null) {
                return false;
            }

            return !snapshotName.equals(current.getName());
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isRegistered() {
        return registered;
    }
}
