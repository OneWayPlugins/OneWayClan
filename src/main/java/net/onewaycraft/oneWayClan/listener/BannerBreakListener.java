package net.onewaycraft.oneWayClan.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import net.onewaycraft.oneWayClan.service.BaseService;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.BannerSerializer;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class BannerBreakListener implements Listener {

    private final OneWayClan plugin;

    public BannerBreakListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    /**
     * ignoreCancelled: if a protection plugin (spawn, WorldGuard, claims) already blocked
     * the break, the banner stays in place and this must not count as a raid.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        BaseService baseService = plugin.getBaseService();
        MessageManager messageManager = plugin.getMessageManager();

        if (!BannerSerializer.isBanner(block.getType())) {
            // Breaking the block under a base banner would pop the banner without a raid
            if (isBaseSupport(block)) {
                event.setCancelled(true);
                messageManager.send(event.getPlayer(), "base.break-banner-first");
            }
            return;
        }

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

        // This is a raid: the base is gone. Clearing it also stops the same spot from
        // being farmed (placing any banner there and breaking it again).
        ClanBase raidedBase = victimClan.getBase();
        synchronized (plugin.getClanLock()) {
            if (victimClan.getBase() != raidedBase) {
                return; // base was moved or already raided in the meantime
            }
            victimClan.setBase(null);
            victimClan.markDirty();
        }

        PlayerIndex playerIndex = plugin.getPlayerIndex();
        ClanCache clanCache = plugin.getClanCache();
        Optional<Clan> optBreakerClan = playerIndex.getClanId(breakerUuid).flatMap(clanCache::get);

        // Prevent default drop and handle manually
        event.setDropItems(false);
        block.getWorld().dropItemNaturally(block.getLocation(),
                createRaidDrop(block, victimClan, optBreakerClan.map(Clan::getTag).orElse(breaker.getName())));

        // Record the raid stat for the attacker clan and notify it
        optBreakerClan.ifPresent(breakerClan -> {
            plugin.getStatsService().recordRaid(breakerClan, victimClan);
            plugin.getClanRepository().saveAsync(breakerClan);
            messageManager.broadcast(breakerClan.getMembers().keySet(), "raid-success",
                    "{clan}", victimClan.getTag());
        });

        plugin.getClanRepository().saveAsync(victimClan);

        // Notify the victim clan about the raid
        messageManager.broadcast(victimClan.getMembers().keySet(), "base-raided",
                "{player}", breaker.getName());

        playRaidSound(victimClan);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        protectBases(event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        protectBases(event.blockList());
    }

    /**
     * Explosions don't fire BlockBreakEvent: keep base banners (and the blocks they stand on)
     * out of the explosion so a base can only be raided by breaking the banner.
     */
    private void protectBases(List<Block> blocks) {
        BaseService baseService = plugin.getBaseService();
        blocks.removeIf(block ->
                (BannerSerializer.isBanner(block.getType())
                        && baseService.hasBannerAt(block.getLocation()).isPresent())
                        || isBaseSupport(block));
    }

    private boolean isBaseSupport(Block block) {
        return BannerSerializer.isBanner(block.getRelative(BlockFace.UP).getType())
                && plugin.getBaseService().baseAbove(block).isPresent();
    }

    private ItemStack createRaidDrop(Block block, Clan victimClan, String raiderName) {
        ItemStack bannerItem = new ItemStack(block.getType());
        ItemMeta meta = bannerItem.getItemMeta();
        if (meta == null) {
            return bannerItem;
        }

        // Copy banner patterns from the block state
        if (block.getState() instanceof org.bukkit.block.Banner bannerState
                && meta instanceof BannerMeta bannerMeta) {
            bannerMeta.setPatterns(bannerState.getPatterns());
        }

        meta.displayName(Component.text("Bandeira do cla " + victimClan.getTag())
                .color(NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Raidado por: " + raiderName)
                        .color(NamedTextColor.RED)
                        .decoration(TextDecoration.ITALIC, false)
        ));

        bannerItem.setItemMeta(meta);
        return bannerItem;
    }

    private void playRaidSound(Clan victimClan) {
        ConfigManager configManager = plugin.getConfigManager();
        if (!configManager.isRaidSoundEnabled()) {
            return;
        }

        Sound raidSound = configManager.getRaidSound();
        float volume = configManager.getRaidSoundVolume();
        float pitch = configManager.getRaidSoundPitch();

        for (UUID memberUuid : victimClan.getMembers().keySet()) {
            Player member = Bukkit.getPlayer(memberUuid);
            if (member != null && member.isOnline()) {
                // The member can be in another region: run on the member's own thread (Folia-safe)
                SchedulerUtil.runAtEntity(plugin, member,
                        () -> member.playSound(member.getLocation(), raidSound, volume, pitch));
            }
        }
    }
}
