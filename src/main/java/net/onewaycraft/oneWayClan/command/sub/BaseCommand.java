package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.BannerSerializer;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BaseCommand implements SubCommand {

    private final OneWayClan plugin;

    /**
     * Set of player UUIDs currently waiting for teleport.
     * Used to cancel teleport if player moves.
     */
    private static final Set<UUID> PENDING_TELEPORTS = ConcurrentHashMap.newKeySet();

    public BaseCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    /**
     * Checks if a player has a pending teleport and cancels it if they moved.
     * Called from PlayerMoveListener.
     */
    public static boolean hasPendingTeleport(UUID playerUuid) {
        return PENDING_TELEPORTS.contains(playerUuid);
    }

    /**
     * Cancels a pending teleport for a player.
     */
    public static void cancelTeleport(UUID playerUuid) {
        PENDING_TELEPORTS.remove(playerUuid);
    }

    @Override
    public void execute(Player player, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("definir")) {
            handleSetBase(player);
        } else {
            handleTeleport(player);
        }
    }

    /**
     * Runs on the player's own thread (main thread on Paper, the player's region on Folia),
     * so the block at the player's feet can be read and changed directly.
     */
    private void handleSetBase(Player player) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) return;

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) return;

        Clan clan = clanOpt.get();

        // Permission check
        Optional<ClanMember> memberOpt = clan.getMemberByUuid(playerUuid);
        if (memberOpt.isEmpty() || !PermissionUtil.canSetBase(memberOpt.get().getRole())) {
            msg.send(player, "command.no-permission");
            return;
        }

        Location loc = player.getLocation();
        Block block = loc.getBlock();
        Block below = block.getRelative(BlockFace.DOWN);

        // Only place the banner where a player could place one by hand: the block must be
        // free (air, grass, snow layer...) and stand on something solid. Never replace
        // chests, slabs, farmland or any other existing block.
        boolean freeSpot = block.getType().isAir() || (block.isReplaceable() && !block.isLiquid());
        if (!freeSpot || !below.isSolid()) {
            msg.send(player, "clan.base.invalid-location");
            return;
        }

        Optional<Clan> baseOwner = plugin.getBaseService().hasBannerAt(block.getLocation());
        if (baseOwner.isPresent() && !baseOwner.get().getId().equals(clan.getId())) {
            msg.send(player, "clan.base.invalid-location");
            return;
        }

        // Ask protection plugins (WorldGuard, GriefPrevention, ...) whether this player may
        // place a block here, by firing the same event a normal placement would fire.
        Material bannerMaterial = BannerSerializer.bannerMaterial(clan.getBannerBaseColor());
        BlockPlaceEvent placeEvent = new BlockPlaceEvent(block, block.getState(), below,
                new ItemStack(bannerMaterial), player, true, EquipmentSlot.HAND);
        if (!placeEvent.callEvent() || !placeEvent.canBuild()) {
            msg.send(player, "clan.base.protected-location");
            return;
        }

        // Remove the old banner if the clan already had a base somewhere else
        ClanBase oldBase = clan.getBase();
        if (oldBase != null) {
            Location oldLoc = oldBase.toLocation(plugin.getServer());
            if (oldLoc != null && !isSameBlock(oldLoc, block)) {
                // The old base can be in another region: run on its owning thread (Folia-safe)
                SchedulerUtil.runAtLocation(plugin, oldLoc, () -> {
                    Block oldBlock = oldLoc.getBlock();
                    if (BannerSerializer.isBanner(oldBlock.getType())) {
                        oldBlock.setType(Material.AIR);
                    }
                });
            }
        }

        // Place the clan's banner (custom design if set via /bandeira)
        BannerSerializer.applyToBlock(block, clan.getBannerBaseColor(), clan.getBannerPatterns());

        ClanBase base = new ClanBase(
                loc.getWorld().getName(),
                loc.getX(), loc.getY(), loc.getZ(),
                loc.getYaw(), loc.getPitch(),
                clan.getBannerBaseColor(),
                clan.getBannerPatterns()
        );

        clan.setBase(base);
        clan.markDirty();

        plugin.getClanRepository().saveAsync(clan);

        msg.send(player, "clan.base.set-success");
    }

    private static boolean isSameBlock(Location location, Block block) {
        return location.getWorld() != null
                && location.getWorld().equals(block.getWorld())
                && location.getBlockX() == block.getX()
                && location.getBlockY() == block.getY()
                && location.getBlockZ() == block.getZ();
    }

    private void handleTeleport(Player player) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        // Check if already has a pending teleport
        if (PENDING_TELEPORTS.contains(playerUuid)) {
            msg.send(player, "clan.base.already-teleporting");
            return;
        }

        Location targetLoc = resolveBaseLocation(player, msg);
        if (targetLoc == null) {
            return;
        }

        int delayTicks = plugin.getConfigManager().getBaseTeleportDelayTicks();

        if (delayTicks <= 0) {
            // Instant teleport
            SchedulerUtil.runAtEntity(plugin, player, () -> player.teleportAsync(targetLoc));
            msg.send(player, "clan.base.teleported");
        } else {
            // Delayed teleport with movement cancellation
            PENDING_TELEPORTS.add(playerUuid);

            msg.send(player, "clan.base.teleporting",
                    "{seconds}", String.valueOf(delayTicks / 20));

            SchedulerUtil.runAtEntityDelayed(plugin, player, () -> {
                // Check if teleport was cancelled (player moved)
                if (!PENDING_TELEPORTS.remove(playerUuid)) {
                    return; // Teleport was cancelled
                }

                if (!player.isOnline()) {
                    return;
                }

                // Re-check now: during the delay the player may have been kicked, the clan
                // disbanded, the base raided or moved.
                Location currentTarget = resolveBaseLocation(player, msg);
                if (currentTarget == null) {
                    return;
                }

                player.teleportAsync(currentTarget);
                msg.send(player, "clan.base.teleported");
            }, delayTicks);
        }
    }

    /**
     * Returns the current base location of the player's clan, or null (after telling the
     * player why) if they are not in a clan, the clan has no base, or its world is missing.
     */
    private Location resolveBaseLocation(Player player, MessageManager msg) {
        Optional<Clan> clanOpt = plugin.getPlayerIndex().getClanId(player.getUniqueId())
                .flatMap(plugin.getClanCache()::get);
        if (clanOpt.isEmpty()) {
            msg.send(player, "command.not-in-clan");
            return null;
        }

        ClanBase base = clanOpt.get().getBase();
        if (base == null) {
            msg.send(player, "clan.base.not-set");
            return null;
        }

        Location targetLoc = base.toLocation(plugin.getServer());
        if (targetLoc == null) {
            msg.send(player, "clan.base.world-not-found");
            return null;
        }
        return targetLoc;
    }

    @Override
    public String getName() {
        return "base";
    }

    @Override
    public String getUsage() {
        return "/cla base [definir]";
    }

    @Override
    public ClanRole getMinimumRole() {
        return null; // RECRUTA can teleport, but LIDER needed to set -- checked internally
    }

    @Override
    public boolean requiresClan() {
        return true;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return List.of("definir").stream()
                    .filter(s -> s.startsWith(partial))
                    .toList();
        }
        return Collections.emptyList();
    }
}
