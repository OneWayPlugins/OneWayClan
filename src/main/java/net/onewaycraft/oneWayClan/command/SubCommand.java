package net.onewaycraft.oneWayClan.command;

import net.onewaycraft.oneWayClan.model.ClanRole;
import org.bukkit.entity.Player;

import java.util.List;

public interface SubCommand {

    void execute(Player player, String[] args);

    String getName();

    String getUsage();

    ClanRole getMinimumRole();

    boolean requiresClan();

    List<String> tabComplete(Player player, String[] args);
}
