package net.onewaycraft.oneWayClan.storage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class MessageManager {

    private final JavaPlugin plugin;
    private final MiniMessage miniMessage;
    private Map<String, String> messages;

    public MessageManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.miniMessage = MiniMessage.miniMessage();
        this.messages = new HashMap<>();
        loadMessages();
    }

    private void loadMessages() {
        plugin.saveResource("lang.yml", false);
        File langFile = new File(plugin.getDataFolder(), "lang.yml");
        YamlConfiguration langConfig = YamlConfiguration.loadConfiguration(langFile);

        messages = new HashMap<>();
        for (String key : langConfig.getKeys(true)) {
            if (langConfig.isString(key)) {
                messages.put(key, langConfig.getString(key));
            }
        }
    }

    public Component get(String key, String... replacements) {
        String raw = messages.get(key);
        if (raw == null) {
            return Component.text("Missing message: " + key, NamedTextColor.RED);
        }

        // Resolve {prefix} placeholder first
        String prefix = messages.getOrDefault("prefix", "");
        raw = raw.replace("{prefix}", prefix);

        // Apply replacement pairs: {placeholder}, value, {placeholder2}, value2
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            raw = raw.replace(replacements[i], replacements[i + 1]);
        }

        return miniMessage.deserialize(raw);
    }

    public void send(CommandSender target, String key, String... replacements) {
        target.sendMessage(get(key, replacements));
    }

    public void send(Player target, String key, String... replacements) {
        target.sendMessage(get(key, replacements));
    }

    public void broadcast(Collection<UUID> playerUuids, String key, String... replacements) {
        Component component = get(key, replacements);
        for (UUID uuid : playerUuids) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                player.sendMessage(component);
            }
        }
    }

    /**
     * Gets the raw (unprocessed) message string for a key.
     * Returns null if the key doesn't exist.
     */
    public String getRaw(String key) {
        return messages.get(key);
    }

    public void reload() {
        loadMessages();
    }
}
