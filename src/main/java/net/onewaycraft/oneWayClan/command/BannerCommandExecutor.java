package net.onewaycraft.oneWayClan.command;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.BannerSerializer;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class BannerCommandExecutor implements CommandExecutor {

    private final OneWayClan plugin;

    public BannerCommandExecutor(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando so pode ser usado por jogadores.");
            return true;
        }

        synchronized (plugin.getClanLock()) {
            setBanner(player);
        }
        return true;
    }

    private void setBanner(Player player) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        // Check player is in a clan
        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) {
            msg.send(player, "command.not-in-clan");
            return;
        }

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) {
            msg.send(player, "command.not-in-clan");
            return;
        }

        Clan clan = clanOpt.get();

        // Check role is at least SUBLIDER
        Optional<ClanMember> memberOpt = clan.getMemberByUuid(playerUuid);
        if (memberOpt.isEmpty() || !memberOpt.get().getRole().isAtLeast(ClanRole.SUBLIDER)) {
            msg.send(player, "command.no-permission");
            return;
        }

        // Check player is holding a banner
        ItemStack heldItem = player.getInventory().getItemInMainHand();
        if (!isBanner(heldItem) || !(heldItem.getItemMeta() instanceof BannerMeta bannerMeta)) {
            msg.send(player, "banner.not-holding-banner");
            return;
        }

        // Get base color from the Material type (e.g., RED_BANNER -> RED)
        String baseColor = extractBaseColor(heldItem.getType());
        List<Map<String, String>> patterns = BannerSerializer.serializePatterns(bannerMeta);

        // Store on the Clan object (persisted in its own columns)
        clan.setBannerBaseColor(baseColor);
        clan.setBannerPatterns(patterns);

        // Keep the copy stored with the base in sync and update the physical banner
        ClanBase base = clan.getBase();
        if (base != null) {
            clan.setBase(new ClanBase(base.getWorldName(), base.getX(), base.getY(), base.getZ(),
                    base.getYaw(), base.getPitch(), baseColor, patterns));
            updatePhysicalBanner(base, baseColor, patterns);
        }

        clan.markDirty();
        plugin.getClanRepository().saveAsync(clan);

        msg.send(player, "banner.set-success");
    }

    /**
     * Updates the physical banner block at the clan's base location
     * to reflect the new banner design.
     */
    private void updatePhysicalBanner(ClanBase base, String baseColor, List<Map<String, String>> patterns) {
        Location baseLoc = base.toLocation(plugin.getServer());
        if (baseLoc == null) return;

        // The base can be in another region: run on its owning thread (Folia-safe)
        SchedulerUtil.runAtLocation(plugin, baseLoc, () -> {
            Block block = baseLoc.getBlock();
            // Only update if it's still a standing banner
            if (!BannerSerializer.isBanner(block.getType()) || block.getType().name().endsWith("_WALL_BANNER")) {
                return;
            }
            BannerSerializer.applyToBlock(block, baseColor, patterns);
        });
    }

    /**
     * Extracts the base color name from a banner Material type.
     * e.g., RED_BANNER -> RED, WHITE_BANNER -> WHITE
     */
    private String extractBaseColor(Material material) {
        String name = material.name();
        // Remove _BANNER or _WALL_BANNER suffix
        if (name.endsWith("_WALL_BANNER")) {
            return name.substring(0, name.length() - "_WALL_BANNER".length());
        }
        if (name.endsWith("_BANNER")) {
            return name.substring(0, name.length() - "_BANNER".length());
        }
        return "WHITE";
    }

    private boolean isBanner(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return false;
        String name = item.getType().name();
        return name.endsWith("_BANNER") && !name.equals("BANNER_PATTERN");
    }
}
