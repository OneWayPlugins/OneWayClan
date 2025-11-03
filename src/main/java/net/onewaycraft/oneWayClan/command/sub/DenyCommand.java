package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.ClanInvite;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class DenyCommand implements SubCommand {

    private final OneWayClan plugin;

    public DenyCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        Optional<ClanInvite> inviteOpt = plugin.getInviteCache().getInvite(playerUuid);
        if (inviteOpt.isEmpty()) {
            msg.send(player, "clan.invite.no-pending");
            return;
        }

        ClanInvite invite = inviteOpt.get();
        plugin.getInviteCache().removeInvite(playerUuid);

        msg.send(player, "clan.invite.denied", "{tag}", invite.getClanTag());
    }

    @Override
    public String getName() {
        return "recusar";
    }

    @Override
    public String getUsage() {
        return "/cla recusar";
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
