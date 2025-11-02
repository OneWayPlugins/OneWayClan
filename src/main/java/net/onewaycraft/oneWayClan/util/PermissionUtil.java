package net.onewaycraft.oneWayClan.util;

import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.ConfigManager.Permission;

/**
 * Utility class for checking role-based permissions.
 * Permissions are configurable via config.yml and loaded through ConfigManager.
 */
public final class PermissionUtil {

    private static ConfigManager configManager;

    private PermissionUtil() {}

    /**
     * Initializes the PermissionUtil with the ConfigManager.
     * Must be called once during plugin startup.
     */
    public static void init(ConfigManager configManager) {
        PermissionUtil.configManager = configManager;
    }

    public static boolean canKick(ClanRole actor, ClanRole target) {
        return configManager.hasPermission(actor, Permission.KICK) && actor.isHigherThan(target);
    }

    public static boolean canPromote(ClanRole actor) {
        return configManager.hasPermission(actor, Permission.PROMOTE);
    }

    public static boolean canDemote(ClanRole actor) {
        return configManager.hasPermission(actor, Permission.DEMOTE);
    }

    public static boolean canInvite(ClanRole actor) {
        return configManager.hasPermission(actor, Permission.INVITE);
    }

    public static boolean canSetBase(ClanRole actor) {
        return configManager.hasPermission(actor, Permission.SET_BASE);
    }

    public static boolean canDisband(ClanRole actor) {
        return configManager.hasPermission(actor, Permission.DISBAND);
    }

    public static boolean canTogglePvp(ClanRole actor) {
        return configManager.hasPermission(actor, Permission.TOGGLE_PVP);
    }

    public static boolean canManageAlliance(ClanRole actor) {
        return configManager.hasPermission(actor, Permission.MANAGE_ALLIANCE);
    }

    public static boolean canManageChatAllies(ClanRole actor) {
        return configManager.hasPermission(actor, Permission.MANAGE_CHAT_ALLIES);
    }
}
