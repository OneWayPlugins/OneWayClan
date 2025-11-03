package net.onewaycraft.oneWayClan.integration;

import net.onewaycraft.oneWayClan.OneWayClan;
import org.bukkit.Bukkit;

public final class PlaceholderAPIHook {

    private PlaceholderAPIHook() {}

    public static void register(OneWayClan plugin) {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new ClanExpansion(plugin).register();
            plugin.getLogger().info("PlaceholderAPI integration enabled.");
        }
    }
}
