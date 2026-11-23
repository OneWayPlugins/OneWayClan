package net.onewaycraft.oneWayClan.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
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

    private static final String DEFAULT_CHAT_FORMAT =
            "<gray>[<gold>{tag}</gold>]</gray> <white>{player}</white>: <gray>{message}</gray>";
    private static final String DEFAULT_SPY_FORMAT =
            "<dark_gray>[SPY] <gray>[<gold>{tag}</gold>]</gray> <white>{player}</white>: <gray>{message}</gray></dark_gray>";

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

        MessageManager messageManager = plugin.getMessageManager();
        Optional<Clan> optClan = plugin.getPlayerIndex().getClanId(playerUuid)
                .flatMap(plugin.getClanCache()::get);

        // Remove all viewers so nobody receives the original message through the normal pipeline.
        // We do NOT cancel the event — cancelling can cause issues with chat plugins like NChat
        // that listen with ignoreCancelled=false or re-process cancelled events.
        // By clearing viewers, the event technically fires but delivers to nobody.
        event.viewers().clear();

        if (optClan.isEmpty()) {
            // Toggle left over from a clan the player no longer belongs to: the player
            // believes this message is private, so drop it instead of making it public.
            ChatCommand.removeToggle(playerUuid);
            ChatControlHook.clearWriteChannelSnapshot(playerUuid);
            messageManager.send(player, "clan.chat.no-longer-in-clan");
            return;
        }

        // Serialize the original message to plain text
        String plainMessage = PlainTextComponentSerializer.plainText().serialize(event.message());

        // Deliver the message
        deliverClanMessage(plugin, optClan.get(), player, plainMessage, messageManager);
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
        // ChatControl mute / rules / anti-spam (no-op when ChatControl isn't installed)
        String message = ChatControlHook.moderateClanMessage(plugin, sender, plainMessage);
        if (message == null) {
            return;
        }

        ClanCache clanCache = plugin.getClanCache();
        Component formatted = buildComponent(messageManager.getRaw("chat-format"), DEFAULT_CHAT_FORMAT,
                clan, sender, message, messageManager);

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
            Component spyFormatted = buildComponent(messageManager.getRaw("clan.chat.spy-format"),
                    DEFAULT_SPY_FORMAT, clan, sender, message, messageManager);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (recipients.contains(online.getUniqueId())) continue;
                if (online.hasPermission(spyPermission)) {
                    online.sendMessage(spyFormatted);
                }
            }
        }

        // Log to console
        if (config.isClanChatLogToConsole()) {
            plugin.getLogger().info("[ClanChat] [" + clan.getTag() + "] " + sender.getName() + ": " + message);
        }
    }

    /**
     * Builds a chat line from a lang.yml format. The player's text, name and the clan tag are
     * inserted as unparsed placeholders: MiniMessage tags typed by the player (click, hover,
     * colors...) show up as literal text instead of being interpreted.
     */
    private static Component buildComponent(String format, String defaultFormat, Clan clan, Player player,
                                            String message, MessageManager messageManager) {
        if (format == null) {
            format = defaultFormat;
        }

        // {prefix} comes from lang.yml (trusted), so it is inlined as MiniMessage
        String prefix = messageManager.getRaw("prefix");
        format = format.replace("{prefix}", prefix != null ? prefix : "");

        // User-controlled values become placeholder tags resolved as plain text
        format = format.replace("{tag}", "<clan_tag>")
                .replace("{clan}", "<clan_tag>")
                .replace("{player}", "<clan_player>")
                .replace("{message}", "<clan_message>");

        return MiniMessage.miniMessage().deserialize(format, TagResolver.resolver(
                Placeholder.unparsed("clan_tag", clan.getTag()),
                Placeholder.unparsed("clan_player", player.getName()),
                Placeholder.unparsed("clan_message", message)
        ));
    }
}
