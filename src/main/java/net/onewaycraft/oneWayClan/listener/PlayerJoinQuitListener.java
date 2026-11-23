package net.onewaycraft.oneWayClan.listener;

import net.onewaycraft.oneWayClan.OneWayClan;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerJoinQuitListener implements Listener {

    private final OneWayClan plugin;

    public PlayerJoinQuitListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        // Clan chat toggle, ChatControl snapshot, pending teleport, pending leadership transfer
        plugin.clearPlayerState(event.getPlayer().getUniqueId());
    }
}
