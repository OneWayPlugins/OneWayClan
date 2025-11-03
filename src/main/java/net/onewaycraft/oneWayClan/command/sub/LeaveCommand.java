package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class LeaveCommand implements SubCommand {

    private final OneWayClan plugin;

    public LeaveCommand(OneWayClan plugin) {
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

        // Leader cannot leave -- must disband instead
        Optional<ClanMember> memberOpt = clan.getMemberByUuid(playerUuid);
        if (memberOpt.isPresent() && memberOpt.get().getRole() == ClanRole.LIDER) {
            msg.send(player, "clan.leave.leader-cannot-leave");
            return;
        }

        // Remove player
        clan.removeMember(playerUuid);
        plugin.getPlayerIndex().remove(playerUuid);
        clan.markDirty();

        SchedulerUtil.runAsync(plugin, () -> plugin.getClanRepository().saveClan(clan));

        msg.send(player, "clan.leave.success", "{tag}", clan.getTag());
        msg.broadcast(clan.getMembers().keySet(), "clan.leave.broadcast",
                "{player}", player.getName());
    }

    @Override
    public String getName() {
        return "sair";
    }

    @Override
    public String getUsage() {
        return "/cla sair";
    }

    @Override
    public ClanRole getMinimumRole() {
        return null;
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
