package net.onewaycraft.oneWayClan.integration;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.sub.ChatCommand;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.mineacademy.chatcontrol.api.ChannelJoinEvent;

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
     *
     * <p>Note: bypass-mute-on-clan-chat is handled when the clan message is sent
     * (ChatControlHook#moderateClanMessage). Mutes themselves are never cancelled.</p>
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChannelJoin(ChannelJoinEvent event) {
        disableClanChatIfActive(event.getCache().getUniqueId());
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
