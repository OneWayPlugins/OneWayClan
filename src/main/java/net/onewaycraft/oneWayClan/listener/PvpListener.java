package net.onewaycraft.oneWayClan.listener;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.service.PvpService;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.projectiles.ProjectileSource;

public class PvpListener implements Listener {

    private final OneWayClan plugin;

    public PvpListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        // The victim must be a player
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }

        // Resolve the attacker
        Player attacker = resolveAttacker(event);
        if (attacker == null) {
            return;
        }

        // Check if the attacker is allowed to damage the victim
        PvpService pvpService = plugin.getPvpService();
        if (!pvpService.canDamage(attacker, victim)) {
            event.setCancelled(true);
        }
    }

    private Player resolveAttacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) {
            return player;
        }

        if (event.getDamager() instanceof Projectile projectile) {
            ProjectileSource source = projectile.getShooter();
            if (source instanceof Player shooter) {
                return shooter;
            }
        }

        return null;
    }
}
