package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class DemoteCommand implements SubCommand {

    private final OneWayClan plugin;

    public DemoteCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();

        if (args.length < 1) {
            msg.send(player, "clan.demote.usage");
            return;
        }

        String targetName = args[0];
        UUID playerUuid = player.getUniqueId();

        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) return;

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) return;

        Clan clan = clanOpt.get();

        UUID targetUuid = findMemberByName(clan, targetName);
        if (targetUuid == null) {
            msg.send(player, "clan.demote.not-a-member", "{player}", targetName);
            return;
        }

        if (targetUuid.equals(playerUuid)) {
            msg.send(player, "clan.demote.cannot-demote-self");
            return;
        }

        ClanMember actorMember = clan.getMemberByUuid(playerUuid).orElse(null);
        ClanMember targetMember = clan.getMemberByUuid(targetUuid).orElse(null);
        if (actorMember == null || targetMember == null) return;

        // Actor must be higher than target
        if (!actorMember.getRole().isHigherThan(targetMember.getRole())) {
            msg.send(player, "clan.demote.insufficient-rank");
            return;
        }

        ClanRole newRole = targetMember.getRole().demote();
        if (newRole == null) {
            msg.send(player, "clan.demote.min-rank");
            return;
        }

        targetMember.setRole(newRole);
        clan.markDirty();

        plugin.getClanRepository().saveAsync(clan);

        msg.broadcast(clan.getMembers().keySet(), "clan.demote.success",
                "{player}", targetName, "{role}", newRole.getDisplayName());
    }

    private UUID findMemberByName(Clan clan, String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null && clan.isMember(online.getUniqueId())) {
            return online.getUniqueId();
        }
        for (UUID memberUuid : clan.getMembers().keySet()) {
            var offlinePlayer = Bukkit.getOfflinePlayer(memberUuid);
            if (name.equalsIgnoreCase(offlinePlayer.getName())) {
                return memberUuid;
            }
        }
        return null;
    }

    @Override
    public String getName() {
        return "rebaixar";
    }

    @Override
    public String getUsage() {
        return "/cla rebaixar <jogador>";
    }

    @Override
    public ClanRole getMinimumRole() {
        return ClanRole.SUBLIDER;
    }

    @Override
    public ConfigManager.Permission getPermission() {
        return ConfigManager.Permission.DEMOTE;
    }

    @Override
    public boolean requiresClan() {
        return true;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        if (args.length == 1) {
            UUID playerUuid = player.getUniqueId();
            Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
            if (clanIdOpt.isEmpty()) return Collections.emptyList();

            Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
            if (clanOpt.isEmpty()) return Collections.emptyList();

            String partial = args[0].toLowerCase();
            return clanOpt.get().getMembers().keySet().stream()
                    .filter(uuid -> !uuid.equals(playerUuid))
                    .map(uuid -> Bukkit.getOfflinePlayer(uuid).getName())
                    .filter(name -> name != null && name.toLowerCase().startsWith(partial))
                    .toList();
        }
        return Collections.emptyList();
    }
}
