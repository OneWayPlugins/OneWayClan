package net.onewaycraft.oneWayClan.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.command.sub.ChatCommand;
import net.onewaycraft.oneWayClan.integration.ChatControlHook;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class ChatListener implements Listener {

    private final OneWayClan plugin;

    public ChatListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    /**
     * Listens at LOWEST priority so the event is cancelled BEFORE
     * other chat plugins (NChat, etc.) process it.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();

        // Check if clan chat is toggled using ChatCommand's static method
        if (!ChatCommand.isClanChatActive(playerUuid)) {
            return;
        }

        // If the player's write channel changed since they activated clan chat,
        // it means they switched channels (e.g. /channel join global write or /g).
        // Disable clan chat and let the message flow through to ChatControl normally.
        if (ChatControlHook.hasWriteChannelChanged(player)) {
            ChatCommand.removeToggle(playerUuid);
            ChatControlHook.clearWriteChannelSnapshot(playerUuid);
            plugin.getMessageManager().send(player, "clan.chat.disabled");
            return;
        }

        PlayerIndex playerIndex = plugin.getPlayerIndex();
        ClanCache clanCache = plugin.getClanCache();
        MessageManager messageManager = plugin.getMessageManager();

        // Get the player's clan
        Optional<UUID> optClanId = playerIndex.getClanId(playerUuid);
        if (optClanId.isEmpty()) {
            return;
        }

        Optional<Clan> optClan = clanCache.get(optClanId.get());
        if (optClan.isEmpty()) {
            return;
        }

        Clan clan = optClan.get();

        // Remove all viewers so nobody receives the original message through the normal pipeline.
        // We do NOT cancel the event — cancelling can cause issues with chat plugins like NChat
        // that listen with ignoreCancelled=false or re-process cancelled events.
        // By clearing viewers, the event technically fires but delivers to nobody.
        event.viewers().clear();

        // Serialize the original message to plain text
        String plainMessage = PlainTextComponentSerializer.plainText().serialize(event.message());

        // Deliver the message
        deliverClanMessage(plugin, clan, player, plainMessage, messageManager);
    }

    /**
     * Sends a single message to the clan chat without toggling the mode.
     * Used by the /cc command.
     */
    public static void sendDirectMessage(OneWayClan plugin, Player player, String message) {
        PlayerIndex playerIndex = plugin.getPlayerIndex();
        ClanCache clanCache = plugin.getClanCache();
        MessageManager messageManager = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        Optional<UUID> optClanId = playerIndex.getClanId(playerUuid);
        if (optClanId.isEmpty()) {
            messageManager.send(player, "command.not-in-clan");
            return;
        }

        Optional<Clan> optClan = clanCache.get(optClanId.get());
        if (optClan.isEmpty()) {
            messageManager.send(player, "command.not-in-clan");
            return;
        }

        Clan clan = optClan.get();
        deliverClanMessage(plugin, clan, player, message, messageManager);
    }

    /**
     * Core delivery logic shared by toggled chat and /cc.
     * Sends to clan members, chat allies, spies, and logs to console.
     */
    private static void deliverClanMessage(OneWayClan plugin, Clan clan, Player sender,
                                            String plainMessage, MessageManager messageManager) {
        ClanCache clanCache = plugin.getClanCache();
        Component formatted = buildChatComponent(clan, sender, plainMessage, messageManager);

        // Track recipients to avoid duplicate messages to spies
        Set<UUID> recipients = new HashSet<>();

        // Send to all online members of the sender's clan
        for (UUID memberUuid : clan.getMembers().keySet()) {
            Player member = Bukkit.getPlayer(memberUuid);
            if (member != null && member.isOnline()) {
                member.sendMessage(formatted);
                recipients.add(memberUuid);
            }
        }

        // Send to all online members of chat-allied clans
        for (UUID allyClanId : clan.getChatAllies()) {
            Optional<Clan> optAlly = clanCache.get(allyClanId);
            if (optAlly.isEmpty()) continue;

            Clan allyClan = optAlly.get();
            for (UUID allyMemberUuid : allyClan.getMembers().keySet()) {
                if (recipients.contains(allyMemberUuid)) continue;
                Player allyMember = Bukkit.getPlayer(allyMemberUuid);
                if (allyMember != null && allyMember.isOnline()) {
                    allyMember.sendMessage(formatted);
                    recipients.add(allyMemberUuid);
                }
            }
        }

        // Spy: send to players with spy permission who are NOT already recipients
        ConfigManager config = plugin.getConfigManager();
        String spyPermission = config.getClanChatSpyPermission();
        if (spyPermission != null && !spyPermission.isEmpty()) {
            Component spyFormatted = buildSpyComponent(clan, sender, plainMessage, messageManager);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (recipients.contains(online.getUniqueId())) continue;
                if (online.hasPermission(spyPermission)) {
                    online.sendMessage(spyFormatted);
                }
            }
        }

        // Log to console
        if (config.isClanChatLogToConsole()) {
            plugin.getLogger().info("[ClanChat] [" + clan.getTag() + "] " + sender.getName() + ": " + plainMessage);
        }
    }

    /**
     * Builds the spy-formatted component with a distinct [SPY] prefix.
     */
    private static Component buildSpyComponent(Clan clan, Player player, String plainMessage,
                                                MessageManager messageManager) {
        String spyFormat = messageManager.getRaw("clan.chat.spy-format");
        if (spyFormat == null) {
            spyFormat = "<dark_gray>[SPY] <gray>[<gold>{tag}</gold>]</gray> <white>{player}</white>: <gray>{message}</gray></dark_gray>";
        }

        String prefix = messageManager.getRaw("prefix");
        if (prefix != null) {
            spyFormat = spyFormat.replace("{prefix}", prefix);
        }

        spyFormat = spyFormat.replace("{tag}", clan.getTag());
        spyFormat = spyFormat.replace("{clan}", clan.getTag());
        spyFormat = spyFormat.replace("{player}", player.getName());
        spyFormat = spyFormat.replace("{message}", plainMessage);

        return MiniMessage.miniMessage().deserialize(spyFormat);
    }

    /**
     * Builds a formatted chat component using the chat-format from lang.yml.
     */
    private static Component buildChatComponent(Clan clan, Player player, String plainMessage,
                                                 MessageManager messageManager) {
        String chatFormat = messageManager.getRaw("chat-format");
        if (chatFormat == null) {
            chatFormat = "<gray>[<gold>{tag}</gold>]</gray> <white>{player}</white>: <gray>{message}</gray>";
        }
        // Resolve {prefix} if present
        String prefix = messageManager.getRaw("prefix");
        if (prefix != null) {
            chatFormat = chatFormat.replace("{prefix}", prefix);
        }
        // Replace all supported placeholders
        chatFormat = chatFormat.replace("{tag}", clan.getTag());
        chatFormat = chatFormat.replace("{clan}", clan.getTag());
        chatFormat = chatFormat.replace("{player}", player.getName());
        chatFormat = chatFormat.replace("{message}", plainMessage);

        return MiniMessage.miniMessage().deserialize(chatFormat);
    }
}
