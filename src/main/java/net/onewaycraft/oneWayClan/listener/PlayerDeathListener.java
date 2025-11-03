package net.onewaycraft.oneWayClan.listener;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.service.StatsService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

public class PlayerDeathListener implements Listener {

    private final OneWayClan plugin;

    public PlayerDeathListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player dead = event.getEntity();
        StatsService statsService = plugin.getStatsService();

        // Record the death
        statsService.recordDeath(dead.getUniqueId());

        // Record the kill if there is a valid killer
        Player killer = dead.getKiller();
        if (killer != null && !killer.getUniqueId().equals(dead.getUniqueId())) {
            statsService.recordKill(killer.getUniqueId());
        }
    }
}
