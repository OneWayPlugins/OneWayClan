package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class KickCommand implements SubCommand {

    private final OneWayClan plugin;

    public KickCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();

        if (args.length < 1) {
            msg.send(player, "clan.kick.usage");
            return;
        }

        String targetName = args[0];
        UUID playerUuid = player.getUniqueId();

        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) return;

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) return;

        Clan clan = clanOpt.get();

        // Find target member by name (search online and offline via members map)
        Player targetPlayer = Bukkit.getPlayerExact(targetName);
        UUID targetUuid = null;

        if (targetPlayer != null) {
            targetUuid = targetPlayer.getUniqueId();
        } else {
            // Search through clan members by checking cached player names
            for (UUID memberUuid : clan.getMembers().keySet()) {
                var offlinePlayer = Bukkit.getOfflinePlayer(memberUuid);
                if (targetName.equalsIgnoreCase(offlinePlayer.getName())) {
                    targetUuid = memberUuid;
                    break;
                }
            }
        }

        if (targetUuid == null || !clan.isMember(targetUuid)) {
            msg.send(player, "clan.kick.not-a-member", "{player}", targetName);
            return;
        }

        if (targetUuid.equals(playerUuid)) {
            msg.send(player, "clan.kick.cannot-kick-self");
            return;
        }

        ClanMember actorMember = clan.getMemberByUuid(playerUuid).orElse(null);
        ClanMember targetMember = clan.getMemberByUuid(targetUuid).orElse(null);
        if (actorMember == null || targetMember == null) return;

        if (!PermissionUtil.canKick(actorMember.getRole(), targetMember.getRole())) {
            msg.send(player, "clan.kick.insufficient-rank");
            return;
        }

        // Remove the target
        clan.removeMember(targetUuid);
        plugin.getPlayerIndex().remove(targetUuid);
        plugin.clearPlayerState(targetUuid);
        clan.markDirty();

        plugin.getClanRepository().saveAsync(clan);

        msg.send(player, "clan.kick.success", "{player}", targetName);
        msg.broadcast(clan.getMembers().keySet(), "clan.kick.broadcast",
                "{player}", targetName);

        if (targetPlayer != null && targetPlayer.isOnline()) {
            msg.send(targetPlayer, "clan.kick.kicked", "{tag}", clan.getTag());
        }
    }

    @Override
    public String getName() {
        return "expulsar";
    }

    @Override
    public String getUsage() {
        return "/cla expulsar <jogador>";
    }

    @Override
    public ClanRole getMinimumRole() {
        return ClanRole.MEMBRO;
    }

    @Override
    public ConfigManager.Permission getPermission() {
        return ConfigManager.Permission.KICK;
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
