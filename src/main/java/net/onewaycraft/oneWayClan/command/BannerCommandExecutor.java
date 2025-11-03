package net.onewaycraft.oneWayClan.command;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.BannerSerializer;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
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

        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        // Check player is in a clan
        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) {
            msg.send(player, "command.not-in-clan");
            return true;
        }

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) {
            msg.send(player, "command.not-in-clan");
            return true;
        }

        Clan clan = clanOpt.get();

        // Check role is at least SUBLIDER
        Optional<ClanMember> memberOpt = clan.getMemberByUuid(playerUuid);
        if (memberOpt.isEmpty() || !memberOpt.get().getRole().isAtLeast(ClanRole.SUBLIDER)) {
            msg.send(player, "command.no-permission");
            return true;
        }

        // Check player is holding a banner
        ItemStack heldItem = player.getInventory().getItemInMainHand();
        if (!isBanner(heldItem)) {
            msg.send(player, "banner.not-holding-banner");
            return true;
        }

        if (!(heldItem.getItemMeta() instanceof BannerMeta bannerMeta)) {
            msg.send(player, "banner.not-holding-banner");
            return true;
        }

        // Get base color from the Material type (e.g., RED_BANNER -> RED)
        String baseColor = extractBaseColor(heldItem.getType());

        // Serialize the banner patterns
        Map<String, Object> bannerData = BannerSerializer.serialize(bannerMeta);
        @SuppressWarnings("unchecked")
        List<Map<String, String>> patterns = (List<Map<String, String>>) bannerData.get("patterns");

        // Store on the Clan object
        clan.setBannerBaseColor(baseColor);
        clan.setBannerPatterns(patterns);
        clan.markDirty();

        // Update the physical banner at the base location (if base is set)
        updatePhysicalBanner(clan, baseColor, patterns);

        // Save async
        SchedulerUtil.runAsync(plugin, () -> plugin.getClanRepository().saveClan(clan));

        msg.send(player, "banner.set-success");
        return true;
    }

    /**
     * Updates the physical banner block at the clan's base location
     * to reflect the new banner design.
     */
    @SuppressWarnings("deprecation")
    private void updatePhysicalBanner(Clan clan, String baseColor, List<Map<String, String>> patterns) {
        ClanBase base = clan.getBase();
        if (base == null) return;

        Location baseLoc = base.toLocation(plugin.getServer());
        if (baseLoc == null || baseLoc.getWorld() == null) return;

        // Run on the region thread for Folia safety
        SchedulerUtil.runAtLocation(plugin, baseLoc, () -> {
            Block block = baseLoc.getBlock();
            String blockName = block.getType().name();

            // Only update if it's still a banner block
            if (!blockName.endsWith("_BANNER")) return;

            // Set the correct banner color Material
            if (baseColor != null) {
                try {
                    Material bannerMaterial = Material.valueOf(baseColor + "_BANNER");
                    block.setType(bannerMaterial);
                } catch (IllegalArgumentException ignored) {
                    block.setType(Material.WHITE_BANNER);
                }
            }

            // Apply patterns
            if (block.getState() instanceof Banner banner) {
                if (baseColor != null) {
                    try {
                        banner.setBaseColor(DyeColor.valueOf(baseColor));
                    } catch (IllegalArgumentException ignored) {}
                }

                if (patterns != null && !patterns.isEmpty()) {
                    List<Pattern> bannerPatterns = new ArrayList<>();
                    for (Map<String, String> patternData : patterns) {
                        try {
                            DyeColor color = DyeColor.valueOf(patternData.get("color"));
                            PatternType type = PatternType.valueOf(patternData.get("pattern"));
                            bannerPatterns.add(new Pattern(color, type));
                        } catch (IllegalArgumentException ignored) {}
                    }
                    banner.setPatterns(bannerPatterns);
                }
                banner.update();
            }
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
