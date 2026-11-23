package net.onewaycraft.oneWayClan.storage;

import net.onewaycraft.oneWayClan.model.ClanRole;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class ConfigManager {

    private final JavaPlugin plugin;

    private int tagMinLength;
    private int tagMaxLength;
    private List<String> blockedPatterns;
    private int maxMembers;
    private int inviteExpirationSeconds;
    private int baseTeleportDelayTicks;

    private String databaseType;
    private String h2File;
    private String mysqlHost;
    private int mysqlPort;
    private String mysqlDatabase;
    private String mysqlUsername;
    private String mysqlPassword;
    private int poolMaxSize;
    private int poolMinIdle;
    private long poolConnectionTimeout;
    private long poolIdleTimeout;
    private long poolMaxLifetime;

    private int autoSaveIntervalTicks;

    // Raid sound
    private boolean raidSoundEnabled;
    private Sound raidSound;
    private float raidSoundVolume;
    private float raidSoundPitch;

    // Clan chat
    private boolean clanChatLogToConsole;
    private String clanChatSpyPermission;

    // ChatControl integration
    private boolean chatControlEnabled;
    private boolean chatControlPartyEnabled;
    private String chatControlPartyName;
    private boolean chatControlBypassMuteOnClanChat;

    // Configurable permissions (permission key -> minimum role)
    private final Map<Permission, ClanRole> permissions = new EnumMap<>(Permission.class);

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.saveDefaultConfig();
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();

        // Clan settings
        tagMinLength = config.getInt("clan.tag.min-length", 2);
        tagMaxLength = config.getInt("clan.tag.max-length", 5);
        if (tagMaxLength > DatabaseManager.TAG_COLUMN_LENGTH) {
            plugin.getLogger().warning("clan.tag.max-length (" + tagMaxLength + ") is above the database limit of "
                    + DatabaseManager.TAG_COLUMN_LENGTH + ". Using " + DatabaseManager.TAG_COLUMN_LENGTH + ".");
            tagMaxLength = DatabaseManager.TAG_COLUMN_LENGTH;
        }
        if (tagMinLength < 1) tagMinLength = 1;
        if (tagMinLength > tagMaxLength) tagMinLength = tagMaxLength;
        blockedPatterns = config.getStringList("clan.tag.blocked-patterns");
        maxMembers = config.getInt("clan.max-members", 20);
        inviteExpirationSeconds = config.getInt("clan.invite-expiration-seconds", 300);
        baseTeleportDelayTicks = config.getInt("clan.base-teleport-delay-ticks", 60);

        // Permissions
        loadPermissions(config);

        // Database settings
        databaseType = config.getString("database.type", "H2");
        h2File = config.getString("database.h2.file", "onewayclan");
        mysqlHost = config.getString("database.mysql.host", "localhost");
        mysqlPort = config.getInt("database.mysql.port", 3306);
        mysqlDatabase = config.getString("database.mysql.database", "onewayclan");
        mysqlUsername = config.getString("database.mysql.username", "root");
        mysqlPassword = config.getString("database.mysql.password", "");
        poolMaxSize = config.getInt("database.mysql.pool.maximum-pool-size", 10);
        poolMinIdle = config.getInt("database.mysql.pool.minimum-idle", 2);
        poolConnectionTimeout = config.getLong("database.mysql.pool.connection-timeout", 30000L);
        poolIdleTimeout = config.getLong("database.mysql.pool.idle-timeout", 600000L);
        poolMaxLifetime = config.getLong("database.mysql.pool.max-lifetime", 1800000L);

        // Raid sound
        raidSoundEnabled = config.getBoolean("raid-sound.enabled", true);
        String soundName = config.getString("raid-sound.sound", "ENTITY_ENDER_DRAGON_GROWL");
        try {
            raidSound = Sound.valueOf(soundName);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Invalid raid sound '" + soundName + "'. Using default: ENTITY_ENDER_DRAGON_GROWL");
            raidSound = Sound.ENTITY_ENDER_DRAGON_GROWL;
        }
        raidSoundVolume = (float) config.getDouble("raid-sound.volume", 1.0);
        raidSoundPitch = (float) config.getDouble("raid-sound.pitch", 1.0);

        // Clan chat
        clanChatLogToConsole = config.getBoolean("clan-chat.log-to-console", true);
        clanChatSpyPermission = config.getString("clan-chat.spy-permission", "onewayclan.spy");

        // ChatControl integration
        chatControlEnabled = config.getBoolean("integrations.chatcontrol.enabled", true);
        chatControlPartyEnabled = config.getBoolean("integrations.chatcontrol.party.enabled", true);
        chatControlPartyName = config.getString("integrations.chatcontrol.party.name", "onewayclan-party");
        chatControlBypassMuteOnClanChat = config.getBoolean("integrations.chatcontrol.moderation.bypass-mute-on-clan-chat", false);

        // Auto-save
        autoSaveIntervalTicks = config.getInt("auto-save-interval-ticks", 6000);
    }

    private void loadPermissions(FileConfiguration config) {
        for (Permission perm : Permission.values()) {
            String roleStr = config.getString("permissions." + perm.getConfigKey(), perm.getDefaultRole().name());
            ClanRole role = ClanRole.fromString(roleStr);
            if (role == null) {
                plugin.getLogger().warning("Invalid role '" + roleStr + "' for permission '"
                        + perm.getConfigKey() + "'. Using default: " + perm.getDefaultRole().name());
                role = perm.getDefaultRole();
            }
            permissions.put(perm, role);
        }
    }

    /**
     * Gets the minimum role required for a specific permission.
     */
    public ClanRole getMinimumRole(Permission permission) {
        return permissions.getOrDefault(permission, permission.getDefaultRole());
    }

    /**
     * Checks if a role has a specific permission.
     */
    public boolean hasPermission(ClanRole role, Permission permission) {
        return role.isAtLeast(getMinimumRole(permission));
    }

    // --- Getters ---

    public int getTagMinLength() { return tagMinLength; }
    public int getTagMaxLength() { return tagMaxLength; }
    public List<String> getBlockedPatterns() { return blockedPatterns; }
    public int getMaxMembers() { return maxMembers; }
    public int getInviteExpirationSeconds() { return inviteExpirationSeconds; }
    public int getBaseTeleportDelayTicks() { return baseTeleportDelayTicks; }

    public String getDatabaseType() { return databaseType; }
    public String getH2File() { return h2File; }
    public String getMysqlHost() { return mysqlHost; }
    public int getMysqlPort() { return mysqlPort; }
    public String getMysqlDatabase() { return mysqlDatabase; }
    public String getMysqlUsername() { return mysqlUsername; }
    public String getMysqlPassword() { return mysqlPassword; }
    public int getPoolMaxSize() { return poolMaxSize; }
    public int getPoolMinIdle() { return poolMinIdle; }
    public long getPoolConnectionTimeout() { return poolConnectionTimeout; }
    public long getPoolIdleTimeout() { return poolIdleTimeout; }
    public long getPoolMaxLifetime() { return poolMaxLifetime; }

    public int getAutoSaveIntervalTicks() { return autoSaveIntervalTicks; }

    public boolean isClanChatLogToConsole() { return clanChatLogToConsole; }
    public String getClanChatSpyPermission() { return clanChatSpyPermission; }

    public boolean isChatControlEnabled() { return chatControlEnabled; }
    public boolean isChatControlPartyEnabled() { return chatControlPartyEnabled; }
    public String getChatControlPartyName() { return chatControlPartyName; }
    public boolean isChatControlBypassMuteOnClanChat() { return chatControlBypassMuteOnClanChat; }

    public boolean isRaidSoundEnabled() { return raidSoundEnabled; }
    public Sound getRaidSound() { return raidSound; }
    public float getRaidSoundVolume() { return raidSoundVolume; }
    public float getRaidSoundPitch() { return raidSoundPitch; }

    /**
     * Enum of configurable permissions with their config keys and defaults.
     */
    public enum Permission {
        INVITE("invite", ClanRole.MEMBRO),
        KICK("kick", ClanRole.MEMBRO),
        PROMOTE("promote", ClanRole.SUBLIDER),
        DEMOTE("demote", ClanRole.SUBLIDER),
        SET_BASE("set-base", ClanRole.LIDER),
        DISBAND("disband", ClanRole.LIDER),
        TOGGLE_PVP("toggle-pvp", ClanRole.SUBLIDER),
        MANAGE_ALLIANCE("manage-alliance", ClanRole.SUBLIDER),
        MANAGE_CHAT_ALLIES("manage-chat-allies", ClanRole.SUBLIDER);

        private final String configKey;
        private final ClanRole defaultRole;

        Permission(String configKey, ClanRole defaultRole) {
            this.configKey = configKey;
            this.defaultRole = defaultRole;
        }

        public String getConfigKey() { return configKey; }
        public ClanRole getDefaultRole() { return defaultRole; }
    }
}
