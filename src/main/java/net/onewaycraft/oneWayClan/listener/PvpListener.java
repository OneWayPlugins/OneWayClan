package net.onewaycraft.oneWayClan.listener;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.service.PvpService;
import org.bukkit.entity.AnimalTamer;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.projectiles.ProjectileSource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Blocks damage between players of the same clan (or allied clans) when clan PvP is off.
 * Covers direct hits, projectiles, tamed animals, TNT and harmful potions (splash and lingering).
 */
public class PvpListener implements Listener {

    private final OneWayClan plugin;

    public PvpListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        // The victim must be a player
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }

        Player attacker = resolvePlayer(event.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }

        if (!pvpService().canDamage(attacker, victim)) {
            event.setCancelled(true);
        }
    }

    /**
     * Harmful splash potions (poison, weakness, slowness, ...) apply their effects without
     * a damage event, so protected players are removed from the splash here.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPotionSplash(PotionSplashEvent event) {
        ThrownPotion potion = event.getPotion();
        if (!(potion.getShooter() instanceof Player thrower)) {
            return;
        }
        if (!hasHarmfulEffect(potion.getEffects())) {
            return;
        }

        for (LivingEntity affected : event.getAffectedEntities()) {
            if (affected instanceof Player victim && !victim.equals(thrower)
                    && !pvpService().canDamage(thrower, victim)) {
                event.setIntensity(victim, 0);
            }
        }
    }

    /**
     * Lingering potion clouds apply effects periodically through this event.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAreaEffectCloudApply(AreaEffectCloudApplyEvent event) {
        AreaEffectCloud cloud = event.getEntity();
        if (!(cloud.getSource() instanceof Player thrower)) {
            return;
        }
        if (!hasHarmfulEffect(cloudEffects(cloud))) {
            return;
        }

        event.getAffectedEntities().removeIf(affected ->
                affected instanceof Player victim && !victim.equals(thrower)
                        && !pvpService().canDamage(thrower, victim));
    }

    /**
     * Resolves the player responsible for damage dealt by an entity: the player itself,
     * the shooter of a projectile (arrows, tridents, splash potions, fireworks...), the
     * owner of a tamed animal, the player who ignited TNT, or the thrower of a lingering cloud.
     */
    private Player resolvePlayer(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile) {
            ProjectileSource source = projectile.getShooter();
            return source instanceof Player shooter ? shooter : null;
        }
        if (damager instanceof Tameable tameable) {
            AnimalTamer owner = tameable.getOwner();
            return owner instanceof Player player ? player : null;
        }
        if (damager instanceof TNTPrimed tnt) {
            Entity source = tnt.getSource();
            return source == null ? null : resolvePlayer(source);
        }
        if (damager instanceof AreaEffectCloud cloud) {
            ProjectileSource source = cloud.getSource();
            return source instanceof Player player ? player : null;
        }
        return null;
    }

    private static Collection<PotionEffect> cloudEffects(AreaEffectCloud cloud) {
        List<PotionEffect> effects = new ArrayList<>(cloud.getCustomEffects());
        PotionType baseType = cloud.getBasePotionType();
        if (baseType != null) {
            effects.addAll(baseType.getPotionEffects());
        }
        return effects;
    }

    private static boolean hasHarmfulEffect(Collection<PotionEffect> effects) {
        for (PotionEffect effect : effects) {
            if (effect.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL) {
                return true;
            }
        }
        return false;
    }

    private PvpService pvpService() {
        return plugin.getPvpService();
    }
}
