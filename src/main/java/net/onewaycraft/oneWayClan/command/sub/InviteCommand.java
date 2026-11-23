package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanInvite;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class InviteCommand implements SubCommand {

    private final OneWayClan plugin;

    public InviteCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();

        if (args.length < 1) {
            msg.send(player, "clan.invite.usage");
            return;
        }

        String targetName = args[0];
        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null || !target.isOnline()) {
            msg.send(player, "clan.invite.player-not-found", "{player}", targetName);
            return;
        }

        UUID targetUuid = target.getUniqueId();

        if (targetUuid.equals(player.getUniqueId())) {
            msg.send(player, "clan.invite.cannot-invite-self");
            return;
        }

        // Target must not be in a clan
        if (plugin.getPlayerIndex().isInClan(targetUuid)) {
            msg.send(player, "clan.invite.already-in-clan", "{player}", targetName);
            return;
        }

        // Target must not already have a pending invite
        if (plugin.getInviteCache().hasInvite(targetUuid)) {
            msg.send(player, "clan.invite.already-invited", "{player}", targetName);
            return;
        }

        // Check max members
        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(player.getUniqueId());
        if (clanIdOpt.isEmpty()) return;

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) return;

        Clan clan = clanOpt.get();
        ConfigManager config = plugin.getConfigManager();

        if (clan.getMemberCount() >= config.getMaxMembers()) {
            msg.send(player, "clan.invite.clan-full");
            return;
        }

        // Create the invite
        long expiresAt = System.currentTimeMillis()
                + (config.getInviteExpirationSeconds() * 1000L);

        ClanInvite invite = new ClanInvite(
                player.getUniqueId(), targetUuid, clan.getId(), clan.getTag(), expiresAt);
        plugin.getInviteCache().addInvite(invite);

        msg.send(player, "clan.invite.sent", "{player}", targetName, "{tag}", clan.getTag());
        msg.send(target, "clan.invite.received",
                "{player}", player.getName(), "{tag}", clan.getTag());
    }

    @Override
    public String getName() {
        return "convidar";
    }

    @Override
    public String getUsage() {
        return "/cla convidar <jogador>";
    }

    @Override
    public ClanRole getMinimumRole() {
        return ClanRole.MEMBRO;
    }

    @Override
    public ConfigManager.Permission getPermission() {
        return ConfigManager.Permission.INVITE;
    }

    @Override
    public boolean requiresClan() {
        return true;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return Bukkit.getOnlinePlayers().stream()
                    .filter(p -> !plugin.getPlayerIndex().isInClan(p.getUniqueId()))
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase().startsWith(partial))
                    .toList();
        }
        return Collections.emptyList();
    }
}
