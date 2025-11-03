package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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

    @SuppressWarnings("deprecation")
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

        // Remove the old banner if the clan already has a base set
        ClanBase oldBase = clan.getBase();
        if (oldBase != null) {
            Location oldLoc = oldBase.toLocation(plugin.getServer());
            if (oldLoc != null && oldLoc.getWorld() != null) {
                // Run on the correct region thread (Folia-safe)
                SchedulerUtil.runAtLocation(plugin, oldLoc, () -> {
                    Block oldBlock = oldLoc.getBlock();
                    if (oldBlock.getType().name().endsWith("_BANNER")) {
                        oldBlock.setType(Material.AIR);
                    }
                });
            }
        }

        Location loc = player.getLocation();
        Block block = loc.getBlock();

        // Place a default banner or the clan's custom banner
        if (clan.getBannerBaseColor() != null) {
            try {
                Material bannerMaterial = Material.valueOf(clan.getBannerBaseColor() + "_BANNER");
                block.setType(bannerMaterial);
            } catch (IllegalArgumentException e) {
                block.setType(Material.WHITE_BANNER);
            }
        } else {
            block.setType(Material.WHITE_BANNER);
        }

        // Apply custom banner patterns if the clan has them
        if (block.getState() instanceof Banner banner) {
            if (clan.getBannerBaseColor() != null) {
                try {
                    DyeColor baseColor = DyeColor.valueOf(clan.getBannerBaseColor());
                    banner.setBaseColor(baseColor);
                } catch (IllegalArgumentException ignored) {}
            }

            if (clan.getBannerPatterns() != null) {
                List<Pattern> patterns = new ArrayList<>();
                for (Map<String, String> patternData : clan.getBannerPatterns()) {
                    try {
                        DyeColor color = DyeColor.valueOf(patternData.get("color"));
                        PatternType type = PatternType.valueOf(patternData.get("pattern"));
                        patterns.add(new Pattern(color, type));
                    } catch (IllegalArgumentException ignored) {}
                }
                banner.setPatterns(patterns);
            }
            banner.update();
        }

        ClanBase base = new ClanBase(
                loc.getWorld().getName(),
                loc.getX(), loc.getY(), loc.getZ(),
                loc.getYaw(), loc.getPitch(),
                clan.getBannerBaseColor(),
                clan.getBannerPatterns()
        );

        clan.setBase(base);
        clan.markDirty();

        SchedulerUtil.runAsync(plugin, () -> plugin.getClanRepository().saveClan(clan));

        msg.send(player, "clan.base.set-success");
    }

    private void handleTeleport(Player player) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        // Check if already has a pending teleport
        if (PENDING_TELEPORTS.contains(playerUuid)) {
            msg.send(player, "clan.base.already-teleporting");
            return;
        }

        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) return;

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) return;

        Clan clan = clanOpt.get();
        ClanBase base = clan.getBase();

        if (base == null) {
            msg.send(player, "clan.base.not-set");
            return;
        }

        Location targetLoc = base.toLocation(plugin.getServer());
        if (targetLoc == null) {
            msg.send(player, "clan.base.world-not-found");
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

                if (player.isOnline()) {
                    player.teleportAsync(targetLoc);
                    msg.send(player, "clan.base.teleported");
                }
            }, delayTicks);
        }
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
