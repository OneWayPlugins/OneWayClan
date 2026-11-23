package net.onewaycraft.oneWayClan.command;

import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import org.bukkit.entity.Player;

import java.util.List;

public interface SubCommand {

    void execute(Player player, String[] args);

    String getName();

    String getUsage();

    /**
     * Fixed minimum role, used when {@link #getPermission()} returns null.
     */
    ClanRole getMinimumRole();

    /**
     * Configurable permission (permissions section of config.yml) that defines the
     * minimum role for this command. When non-null it takes precedence over
     * {@link #getMinimumRole()}.
     */
    default ConfigManager.Permission getPermission() {
        return null;
    }

    boolean requiresClan();

    List<String> tabComplete(Player player, String[] args);
}
