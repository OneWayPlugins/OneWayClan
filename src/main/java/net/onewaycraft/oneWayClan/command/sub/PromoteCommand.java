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
import java.util.concurrent.ConcurrentHashMap;

public class PromoteCommand implements SubCommand {

    private final OneWayClan plugin;

    /**
     * Tracks pending leadership transfer confirmations.
     * Key: leader UUID, Value: target UUID waiting for confirmation.
     * Expires after 30 seconds (checked at execution time).
     */
    private static final ConcurrentHashMap<UUID, LeadershipConfirmation> PENDING_TRANSFERS = new ConcurrentHashMap<>();

    public PromoteCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();

        if (args.length < 1) {
            msg.send(player, "clan.promote.usage");
            return;
        }

        String targetName = args[0];
        UUID playerUuid = player.getUniqueId();

        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) return;

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) return;

        Clan clan = clanOpt.get();

        // Find the target UUID in clan members
        UUID targetUuid = findMemberByName(clan, targetName);
        if (targetUuid == null) {
            msg.send(player, "clan.promote.not-a-member", "{player}", targetName);
            return;
        }

        if (targetUuid.equals(playerUuid)) {
            msg.send(player, "clan.promote.cannot-promote-self");
            return;
        }

        ClanMember actorMember = clan.getMemberByUuid(playerUuid).orElse(null);
        ClanMember targetMember = clan.getMemberByUuid(targetUuid).orElse(null);
        if (actorMember == null || targetMember == null) return;

        // Actor must be higher than target's current role
        if (!actorMember.getRole().isHigherThan(targetMember.getRole())) {
            msg.send(player, "clan.promote.insufficient-rank");
            return;
        }

        ClanRole newRole = targetMember.getRole().promote();
        if (newRole == null) {
            msg.send(player, "clan.promote.max-rank");
            return;
        }

        // Cannot promote someone to the same level or higher than the actor
        if (!actorMember.getRole().isHigherThan(newRole) && actorMember.getRole() != ClanRole.LIDER) {
            msg.send(player, "clan.promote.insufficient-rank");
            return;
        }

        // If promoting to LIDER, require confirmation
        if (newRole == ClanRole.LIDER) {
            handleLeadershipTransfer(player, playerUuid, targetUuid, targetName, clan, actorMember, targetMember, msg);
        } else {
            targetMember.setRole(newRole);
            msg.broadcast(clan.getMembers().keySet(), "clan.promote.success",
                    "{player}", targetName, "{role}", newRole.getDisplayName());
            clan.markDirty();
            plugin.getClanRepository().saveAsync(clan);
        }
    }

    private void handleLeadershipTransfer(Player player, UUID playerUuid, UUID targetUuid,
                                           String targetName, Clan clan,
                                           ClanMember actorMember, ClanMember targetMember,
                                           MessageManager msg) {
        LeadershipConfirmation pending = PENDING_TRANSFERS.get(playerUuid);

        // Check if there's a valid pending confirmation for the same target
        if (pending != null && pending.targetUuid().equals(targetUuid) && !pending.isExpired()) {
            // Confirmed! Execute the transfer
            PENDING_TRANSFERS.remove(playerUuid);
            targetMember.setRole(ClanRole.LIDER);
            actorMember.setRole(ClanRole.SUBLIDER);
            msg.broadcast(clan.getMembers().keySet(), "clan.promote.leadership-transferred",
                    "{player}", targetName);
            clan.markDirty();
            plugin.getClanRepository().saveAsync(clan);
        } else {
            // First attempt or different target or expired - ask for confirmation
            PENDING_TRANSFERS.put(playerUuid, new LeadershipConfirmation(targetUuid, System.currentTimeMillis()));
            msg.send(player, "clan.promote.leadership-confirm",
                    "{player}", targetName);
        }
    }

    /**
     * Removes a pending leadership confirmation (e.g. on quit or clan leave).
     */
    public static void removePending(UUID playerUuid) {
        PENDING_TRANSFERS.remove(playerUuid);
    }

    private record LeadershipConfirmation(UUID targetUuid, long timestamp) {
        private static final long EXPIRATION_MS = 30_000L; // 30 seconds

        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > EXPIRATION_MS;
        }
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
        return "promover";
    }

    @Override
    public String getUsage() {
        return "/cla promover <jogador>";
    }

    @Override
    public ClanRole getMinimumRole() {
        return ClanRole.SUBLIDER;
    }

    @Override
    public ConfigManager.Permission getPermission() {
        return ConfigManager.Permission.PROMOTE;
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
