package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanInvite;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class AcceptCommand implements SubCommand {

    private final OneWayClan plugin;

    public AcceptCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        // Player must NOT be in a clan
        if (plugin.getPlayerIndex().isInClan(playerUuid)) {
            msg.send(player, "clan.already-in-clan");
            return;
        }

        // Check for pending invite
        Optional<ClanInvite> inviteOpt = plugin.getInviteCache().getInvite(playerUuid);
        if (inviteOpt.isEmpty()) {
            msg.send(player, "clan.invite.no-pending");
            return;
        }

        ClanInvite invite = inviteOpt.get();

        // Check clan still exists
        Optional<Clan> clanOpt = plugin.getClanCache().get(invite.getClanId());
        if (clanOpt.isEmpty()) {
            msg.send(player, "clan.invite.clan-no-longer-exists");
            plugin.getInviteCache().removeInvite(playerUuid);
            return;
        }

        Clan clan = clanOpt.get();

        // Check max members
        if (clan.getMemberCount() >= plugin.getConfigManager().getMaxMembers()) {
            msg.send(player, "clan.invite.clan-full");
            plugin.getInviteCache().removeInvite(playerUuid);
            return;
        }

        // Add player to clan as RECRUTA
        long now = System.currentTimeMillis();
        ClanMember newMember = new ClanMember(playerUuid, ClanRole.RECRUTA, now);
        clan.addMember(playerUuid, newMember);
        clan.markDirty();

        plugin.getPlayerIndex().set(playerUuid, clan.getId());
        plugin.getInviteCache().removeInvite(playerUuid);

        // Save async
        SchedulerUtil.runAsync(plugin, () -> plugin.getClanRepository().saveClan(clan));

        msg.send(player, "clan.invite.accepted", "{tag}", clan.getTag());
        msg.broadcast(clan.getMembers().keySet(), "clan.invite.member-joined",
                "{player}", player.getName());
    }

    @Override
    public String getName() {
        return "aceitar";
    }

    @Override
    public String getUsage() {
        return "/cla aceitar";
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
