package net.onewaycraft.oneWayClan.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.service.BaseService;
import net.onewaycraft.oneWayClan.service.StatsService;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class BannerBreakListener implements Listener {

    private final OneWayClan plugin;

    public BannerBreakListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();

        // Check if the broken block is a banner
        if (!block.getType().name().endsWith("_BANNER")) {
            return;
        }

        BaseService baseService = plugin.getBaseService();
        PlayerIndex playerIndex = plugin.getPlayerIndex();
        ClanCache clanCache = plugin.getClanCache();
        StatsService statsService = plugin.getStatsService();
        MessageManager messageManager = plugin.getMessageManager();

        // Check if any clan has a base at this banner location
        Optional<Clan> optVictimClan = baseService.hasBannerAt(block.getLocation());
        if (optVictimClan.isEmpty()) {
            return;
        }

        Clan victimClan = optVictimClan.get();
        Player breaker = event.getPlayer();
        UUID breakerUuid = breaker.getUniqueId();

        // If the breaker is in the victim clan, CANCEL the event (protect own banner)
        if (victimClan.isMember(breakerUuid)) {
            event.setCancelled(true);
            messageManager.send(breaker, "base.cannot-break-own");
            return;
        }

        // This is a raid!
        // Prevent default drop and handle manually
        event.setDropItems(false);

        // Create a custom banner drop with name and lore
        ItemStack bannerItem = new ItemStack(block.getType());
        ItemMeta meta = bannerItem.getItemMeta();
        if (meta != null) {
            // Copy banner patterns from the block state if it's a Banner
            if (block.getState() instanceof org.bukkit.block.Banner bannerState) {
                if (meta instanceof org.bukkit.inventory.meta.BannerMeta bannerMeta) {
                    bannerMeta.setPatterns(bannerState.getPatterns());
                }
            }

            // Set display name: "Bandeira do clã <TAG>"
            meta.displayName(Component.text("Bandeira do cla " + victimClan.getTag())
                    .color(NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));

            // Build lore: "Raidado por: <clan tag or player name>"
            String raiderName;
            Optional<UUID> optBreakerClanId = playerIndex.getClanId(breakerUuid);
            if (optBreakerClanId.isPresent()) {
                Optional<Clan> optBreakerClan = clanCache.get(optBreakerClanId.get());
                raiderName = optBreakerClan.map(Clan::getTag).orElse(breaker.getName());
            } else {
                raiderName = breaker.getName();
            }

            meta.lore(List.of(
                    Component.text("Raidado por: " + raiderName)
                            .color(NamedTextColor.RED)
                            .decoration(TextDecoration.ITALIC, false)
            ));

            bannerItem.setItemMeta(meta);
        }

        // Drop the custom banner item at the block location
        block.getWorld().dropItemNaturally(block.getLocation(), bannerItem);

        // Get the breaker's clan (if they have one)
        Optional<UUID> optBreakerClanId = playerIndex.getClanId(breakerUuid);
        if (optBreakerClanId.isPresent()) {
            Optional<Clan> optBreakerClan = clanCache.get(optBreakerClanId.get());
            if (optBreakerClan.isPresent()) {
                Clan breakerClan = optBreakerClan.get();

                // Record the raid stat for the attacker clan
                statsService.recordRaid(breakerClan, victimClan);

                // Notify the breaker's clan
                messageManager.broadcast(breakerClan.getMembers().keySet(), "raid-success",
                        "{clan}", victimClan.getTag());
            }
        }

        // Notify the victim clan about the raid
        messageManager.broadcast(victimClan.getMembers().keySet(), "base-raided",
                "{player}", breaker.getName());

        // Play raid sound to all online victim clan members
        ConfigManager configManager = plugin.getConfigManager();
        if (configManager.isRaidSoundEnabled()) {
            Sound raidSound = configManager.getRaidSound();
            float volume = configManager.getRaidSoundVolume();
            float pitch = configManager.getRaidSoundPitch();

            for (UUID memberUuid : victimClan.getMembers().keySet()) {
                Player member = Bukkit.getPlayer(memberUuid);
                if (member != null && member.isOnline()) {
                    member.playSound(member.getLocation(), raidSound, volume, pitch);
                }
            }
        }
    }
}
