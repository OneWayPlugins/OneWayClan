package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class DisbandCommand implements SubCommand {

    private final OneWayClan plugin;

    public DisbandCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) return;

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) return;

        Clan clan = clanOpt.get();
        UUID clanId = clan.getId();
        String tag = clan.getTag();

        // Broadcast to all members before removing
        msg.broadcast(clan.getMembers().keySet(), "clan.disband.broadcast", "{tag}", tag);

        // Remove all members from the player index
        for (UUID memberUuid : clan.getMembers().keySet()) {
            plugin.getPlayerIndex().remove(memberUuid);
        }

        // Remove allies' references to this clan
        for (UUID allyId : clan.getAllies()) {
            plugin.getClanCache().get(allyId).ifPresent(allyClan -> {
                allyClan.getAllies().remove(clanId);
                allyClan.getChatAllies().remove(clanId);
                allyClan.markDirty();
            });
        }

        // Remove from cache
        plugin.getClanCache().remove(clanId);

        // Delete from database async
        SchedulerUtil.runAsync(plugin, () -> plugin.getClanRepository().deleteClan(clanId));
    }

    @Override
    public String getName() {
        return "destruir";
    }

    @Override
    public String getUsage() {
        return "/cla destruir";
    }

    @Override
    public ClanRole getMinimumRole() {
        return ClanRole.LIDER;
    }

    @Override
    public boolean requiresClan() {
        return true;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        return Collections.emptyList();
    }
}
