package net.onewaycraft.oneWayClan.util;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.bukkit.DyeColor;
import org.bukkit.block.Banner;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.inventory.meta.BannerMeta;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BannerSerializer {

    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();

    private BannerSerializer() {}

    public static Map<String, Object> serialize(BannerMeta bannerMeta) {
        Map<String, Object> data = new HashMap<>();
        data.put("patterns", serializePatterns(bannerMeta.getPatterns()));
        return data;
    }

    public static Map<String, Object> serialize(Banner blockState) {
        Map<String, Object> data = new HashMap<>();
        data.put("baseColor", blockState.getBaseColor().name());
        data.put("patterns", serializePatterns(blockState.getPatterns()));
        return data;
    }

    @SuppressWarnings("deprecation")
    public static void deserializeMeta(Map<String, Object> data, BannerMeta meta) {
        Object patternsObj = data.get("patterns");
        if (patternsObj instanceof List<?> patternList) {
            for (Object entry : patternList) {
                if (entry instanceof Map<?, ?> map) {
                    String color = (String) map.get("color");
                    String pattern = (String) map.get("pattern");
                    if (color != null && pattern != null) {
                        try {
                            DyeColor dyeColor = DyeColor.valueOf(color);
                            PatternType patternType = PatternType.valueOf(pattern);
                            meta.addPattern(new Pattern(dyeColor, patternType));
                        } catch (IllegalArgumentException ignored) {}
                    }
                }
            }
        }
    }

    public static String toJsonString(Map<String, Object> data) {
        return GSON.toJson(data);
    }

    public static Map<String, Object> fromJsonString(String json) {
        if (json == null || json.isBlank()) return new HashMap<>();
        return GSON.fromJson(json, MAP_TYPE);
    }

    @SuppressWarnings("deprecation")
    private static List<Map<String, String>> serializePatterns(List<Pattern> patterns) {
        List<Map<String, String>> list = new ArrayList<>();
        for (Pattern pattern : patterns) {
            Map<String, String> map = new HashMap<>();
            map.put("color", pattern.getColor().name());
            map.put("pattern", pattern.getPattern().getIdentifier());
            list.add(map);
        }
        return list;
    }
}
