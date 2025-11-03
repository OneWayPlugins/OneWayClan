package net.onewaycraft.oneWayClan.integration;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.command.sub.ChatCommand;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.mineacademy.chatcontrol.api.ChannelJoinEvent;
import org.mineacademy.chatcontrol.api.MuteEvent;
import org.mineacademy.chatcontrol.api.PlayerMessageEvent;

import java.util.UUID;

public class ChatControlListener implements Listener {

    private final OneWayClan plugin;

    public ChatControlListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    /**
     * When a player joins a ChatControl channel (e.g. /channel join global write),
     * automatically disable their clan chat toggle so messages go to the new channel
     * instead of being intercepted by the clan chat system.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChannelJoin(ChannelJoinEvent event) {
        disableClanChatIfActive(event.getCache().getUniqueId());
    }

    /**
     * Intercepts ChatControl mute events.
     * When bypass-mute-on-clan-chat is enabled, cancels player mutes
     * for players that are using the internal clan chat.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onMute(MuteEvent event) {
        if (!plugin.getConfigManager().isChatControlBypassMuteOnClanChat()) {
            return;
        }

        if (!event.isPlayerMute() || !event.isMute()) {
            return;
        }

        UUID playerUuid = event.getTargetPlayerUniqueId();
        if (playerUuid == null) {
            return;
        }

        PlayerIndex playerIndex = plugin.getPlayerIndex();

        if (playerIndex.isInClan(playerUuid) && ChatCommand.isClanChatActive(playerUuid)) {
            event.setCancelled(true);
        }
    }

    /**
     * Monitors chat messages processed by ChatControl.
     * Placeholder for future logging/stats integration.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerMessage(PlayerMessageEvent event) {
        // Monitor chat messages from ChatControl for logging/stats if needed in the future
    }

    private void disableClanChatIfActive(UUID playerUuid) {
        if (!ChatCommand.isClanChatActive(playerUuid)) {
            return;
        }

        ChatCommand.removeToggle(playerUuid);
        ChatControlHook.clearWriteChannelSnapshot(playerUuid);

        Player player = plugin.getServer().getPlayer(playerUuid);
        if (player != null) {
            MessageManager msg = plugin.getMessageManager();
            msg.send(player, "clan.chat.disabled");
        }
    }
}
