package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class ListCommand implements SubCommand {

    private final OneWayClan plugin;

    public ListCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();
        Collection<Clan> clans = plugin.getClanCache().getAll();

        if (clans.isEmpty()) {
            msg.send(player, "clan.list.empty");
            return;
        }

        msg.send(player, "clan.list.header");

        for (Clan clan : clans) {
            String leaderName = clan.getLeader()
                    .map(m -> org.bukkit.Bukkit.getOfflinePlayer(m.getUuid()).getName())
                    .orElse("???");

            msg.send(player, "clan.list.entry",
                    "{tag}", clan.getTag(),
                    "{members}", String.valueOf(clan.getMemberCount()),
                    "{leader}", leaderName);
        }
    }

    @Override
    public String getName() {
        return "lista";
    }

    @Override
    public String getUsage() {
        return "/cla lista";
    }

    @Override
    public ClanRole getMinimumRole() {
        return null;
    }

    @Override
    public boolean requiresClan() {
        return false;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        return Collections.emptyList();
    }
}
