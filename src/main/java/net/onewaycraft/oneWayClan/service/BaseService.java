package net.onewaycraft.oneWayClan.service;

import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.storage.ClanRepository;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.BannerSerializer;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Location;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class BaseService {

    private final ClanCache clanCache;
    private final ClanRepository clanRepository;
    private final ConfigManager configManager;
    private final MessageManager messageManager;
    private final JavaPlugin plugin;

    public BaseService(ClanCache clanCache, ClanRepository clanRepository,
                       ConfigManager configManager, MessageManager messageManager, JavaPlugin plugin) {
        this.clanCache = clanCache;
        this.clanRepository = clanRepository;
        this.configManager = configManager;
        this.messageManager = messageManager;
        this.plugin = plugin;
    }

    public void setBase(Player player, Clan clan) {
        ClanMember member = clan.getMembers().get(player.getUniqueId());

        if (member == null || !PermissionUtil.canSetBase(member.getRole())) {
            messageManager.send(player, "clan.no-permission");
            return;
        }

        Location feetLocation = player.getLocation();
        Block block = feetLocation.getBlock();
        String materialName = block.getType().name();

        if (!materialName.endsWith("_BANNER")) {
            messageManager.send(player, "base.not-a-banner");
            return;
        }

        if (!(block.getState() instanceof Banner bannerState)) {
            messageManager.send(player, "base.not-a-banner");
            return;
        }

        Map<String, Object> bannerData = BannerSerializer.serialize(bannerState);
        String baseColor = bannerState.getBaseColor().name();

        @SuppressWarnings("unchecked")
        List<Map<String, String>> patterns = (List<Map<String, String>>) bannerData.get("patterns");

        ClanBase clanBase = new ClanBase(
                feetLocation.getWorld().getName(),
                feetLocation.getX(),
                feetLocation.getY(),
                feetLocation.getZ(),
                feetLocation.getYaw(),
                feetLocation.getPitch(),
                baseColor,
                patterns
        );

        clan.setBase(clanBase);

        saveAsync(clan);

        messageManager.send(player, "base.set-success");
    }

    public void teleportToBase(Player player, Clan clan) {
        ClanBase base = clan.getBase();

        if (base == null) {
            messageManager.send(player, "base.not-set");
            return;
        }

        Location location = base.toLocation(plugin.getServer());

        if (location == null || location.getWorld() == null) {
            messageManager.send(player, "base.world-not-loaded");
            return;
        }

        int delayTicks = configManager.getBaseTeleportDelayTicks();
        int delaySeconds = delayTicks / 20;

        messageManager.send(player, "base.teleporting",
                "{seconds}", String.valueOf(delaySeconds));

        SchedulerUtil.runAtEntityDelayed(plugin, player, () ->
                player.teleportAsync(location), delayTicks);
    }

    public Optional<Clan> hasBannerAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return Optional.empty();
        }

        String worldName = location.getWorld().getName();
        int blockX = location.getBlockX();
        int blockY = location.getBlockY();
        int blockZ = location.getBlockZ();

        for (Clan clan : clanCache.getAll()) {
            ClanBase base = clan.getBase();
            if (base == null) continue;

            if (base.getWorldName().equals(worldName)
                    && (int) base.getX() == blockX
                    && (int) base.getY() == blockY
                    && (int) base.getZ() == blockZ) {
                return Optional.of(clan);
            }
        }

        return Optional.empty();
    }

    private void saveAsync(Clan clan) {
        clan.markDirty();
        SchedulerUtil.runAsync(plugin, () -> clanRepository.saveClan(clan));
    }
}
