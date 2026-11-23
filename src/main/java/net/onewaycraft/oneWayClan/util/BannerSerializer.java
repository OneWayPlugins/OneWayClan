package net.onewaycraft.oneWayClan.util;

import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.inventory.meta.BannerMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Converts banner designs to/from the {@code [{color, pattern}]} form stored in the database,
 * and applies a stored design to a banner block.
 *
 * <p>Patterns are stored by registry key ({@code minecraft:cross}). Data written by older
 * versions used the legacy short code ({@code cr}) and is still understood when reading.</p>
 */
public final class BannerSerializer {

    private BannerSerializer() {}

    public static List<Map<String, String>> serializePatterns(BannerMeta bannerMeta) {
        return serializePatterns(bannerMeta.getPatterns());
    }

    public static List<Map<String, String>> serializePatterns(List<Pattern> patterns) {
        List<Map<String, String>> list = new ArrayList<>();
        for (Pattern pattern : patterns) {
            Map<String, String> map = new HashMap<>();
            map.put("color", pattern.getColor().name());
            map.put("pattern", Registry.BANNER_PATTERN.getKeyOrThrow(pattern.getPattern()).asString());
            list.add(map);
        }
        return list;
    }

    public static List<Pattern> deserializePatterns(List<Map<String, String>> data) {
        List<Pattern> patterns = new ArrayList<>();
        if (data == null) return patterns;
        for (Map<String, String> entry : data) {
            DyeColor color = parseColor(entry.get("color"));
            PatternType type = parsePatternType(entry.get("pattern"));
            if (color != null && type != null) {
                patterns.add(new Pattern(color, type));
            }
        }
        return patterns;
    }

    /**
     * Returns the standing banner material for a dye color name (e.g. RED -> RED_BANNER),
     * or WHITE_BANNER when the color is missing or invalid.
     */
    public static Material bannerMaterial(String baseColor) {
        if (baseColor != null) {
            Material material = Material.matchMaterial(baseColor + "_BANNER");
            if (material != null) return material;
        }
        return Material.WHITE_BANNER;
    }

    /**
     * Places a standing banner with the given design at the block.
     * Must run on the thread that owns the block's region.
     */
    public static void applyToBlock(Block block, String baseColor, List<Map<String, String>> patterns) {
        block.setType(bannerMaterial(baseColor));
        if (block.getState() instanceof Banner banner) {
            banner.setPatterns(deserializePatterns(patterns));
            banner.update(true, false);
        }
    }

    public static boolean isBanner(Material material) {
        return material != null && material.name().endsWith("_BANNER");
    }

    private static DyeColor parseColor(String name) {
        if (name == null) return null;
        try {
            return DyeColor.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @SuppressWarnings({"deprecation", "removal"})
    private static PatternType parsePatternType(String id) {
        if (id == null || id.isEmpty()) return null;

        // Current format: registry key ("minecraft:cross") or enum-style name ("CROSS")
        try {
            NamespacedKey key = id.indexOf(':') >= 0
                    ? NamespacedKey.fromString(id)
                    : NamespacedKey.minecraft(id.toLowerCase(Locale.ROOT));
            if (key != null) {
                PatternType type = Registry.BANNER_PATTERN.get(key);
                if (type != null) return type;
            }
        } catch (IllegalArgumentException ignored) {
            // not a valid key; try the legacy format below
        }

        // Legacy format written by older versions: short identifier ("cr", "bl", ...)
        try {
            return PatternType.getByIdentifier(id);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
