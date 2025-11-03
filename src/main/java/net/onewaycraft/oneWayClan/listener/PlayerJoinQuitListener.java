package net.onewaycraft.oneWayClan.listener;

import net.onewaycraft.oneWayClan.OneWayClan;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerJoinQuitListener implements Listener {

    private final OneWayClan plugin;

    public PlayerJoinQuitListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        // Cache is already loaded at startup.
        // Future: could send pending notifications (alliance requests, etc.)
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Clean up the clan chat toggle state for this player
        plugin.getChatToggles().remove(player.getUniqueId());
    }
}
