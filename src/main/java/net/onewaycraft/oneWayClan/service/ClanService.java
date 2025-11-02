package net.onewaycraft.oneWayClan.service;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ClanRepository;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.ClanValidator;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class ClanService {

    private final ClanCache clanCache;
    private final PlayerIndex playerIndex;
    private final ClanRepository clanRepository;
    private final ConfigManager configManager;
    private final MessageManager messageManager;
    private final JavaPlugin plugin;

    public ClanService(ClanCache clanCache, PlayerIndex playerIndex, ClanRepository clanRepository,
                       ConfigManager configManager, MessageManager messageManager, JavaPlugin plugin) {
        this.clanCache = clanCache;
        this.playerIndex = playerIndex;
        this.clanRepository = clanRepository;
        this.configManager = configManager;
        this.messageManager = messageManager;
        this.plugin = plugin;
    }

    public void createClan(Player creator, String tag) {
        UUID creatorUuid = creator.getUniqueId();

        if (playerIndex.isInClan(creatorUuid)) {
            messageManager.send(creator, "clan.already-in-clan");
            return;
        }

        if (!ClanValidator.isValidTag(tag, configManager.getTagMinLength(), configManager.getTagMaxLength())) {
            messageManager.send(creator, "clan.invalid-tag",
                    "{min}", String.valueOf(configManager.getTagMinLength()),
                    "{max}", String.valueOf(configManager.getTagMaxLength()));
            return;
        }

        if (ClanValidator.isBlocked(tag, configManager.getBlockedPatterns())) {
            messageManager.send(creator, "clan.blocked-tag");
            return;
        }

        if (clanCache.existsByTag(tag)) {
            messageManager.send(creator, "clan.tag-already-exists", "{tag}", tag);
            return;
        }

        Clan clan = new Clan(UUID.randomUUID(), tag, System.currentTimeMillis());
        ClanMember leader = new ClanMember(creatorUuid, ClanRole.LIDER, System.currentTimeMillis());
        clan.addMember(creatorUuid, leader);

        clanCache.put(clan);
        playerIndex.set(creatorUuid, clan.getId());

        saveAsync(clan);

        messageManager.send(creator, "clan.created", "{tag}", tag);
    }

    public void disbandClan(Player player) {
        UUID playerUuid = player.getUniqueId();
        Optional<Clan> optClan = getPlayerClan(playerUuid);

        if (optClan.isEmpty()) {
            messageManager.send(player, "clan.not-in-clan");
            return;
        }

        Clan clan = optClan.get();
        ClanMember member = clan.getMembers().get(playerUuid);

        if (member == null || !PermissionUtil.canDisband(member.getRole())) {
            messageManager.send(player, "clan.no-permission");
            return;
        }

        // Remove all members from the player index
        for (UUID memberUuid : clan.getMembers().keySet()) {
            playerIndex.remove(memberUuid);
        }

        // Broadcast disbandment to online members before removing
        messageManager.broadcast(clan.getMembers().keySet(), "clan.disbanded", "{tag}", clan.getTag());

        // Remove this clan from all other clans' allies and chatAllies
        UUID clanId = clan.getId();
        for (Clan other : clanCache.getAll()) {
            if (other.getAllies().remove(clanId)) {
                other.markDirty();
            }
            if (other.getChatAllies().remove(clanId)) {
                other.markDirty();
            }
        }

        clanCache.remove(clanId);

        SchedulerUtil.runAsync(plugin, () -> clanRepository.deleteClan(clanId));

        messageManager.send(player, "clan.disband-success", "{tag}", clan.getTag());
    }

    public void kickMember(Player kicker, String targetName) {
        UUID kickerUuid = kicker.getUniqueId();
        Optional<Clan> optClan = getPlayerClan(kickerUuid);

        if (optClan.isEmpty()) {
            messageManager.send(kicker, "clan.not-in-clan");
            return;
        }

        Clan clan = optClan.get();
        ClanMember kickerMember = clan.getMembers().get(kickerUuid);

        if (kickerMember == null) {
            messageManager.send(kicker, "clan.not-in-clan");
            return;
        }

        Optional<Map.Entry<UUID, ClanMember>> targetEntry = findMemberByName(clan, targetName);

        if (targetEntry.isEmpty()) {
            messageManager.send(kicker, "clan.member-not-found", "{name}", targetName);
            return;
        }

        UUID targetUuid = targetEntry.get().getKey();
        ClanMember targetMember = targetEntry.get().getValue();

        if (!PermissionUtil.canKick(kickerMember.getRole(), targetMember.getRole())) {
            messageManager.send(kicker, "clan.no-permission");
            return;
        }

        clan.removeMember(targetUuid);
        playerIndex.remove(targetUuid);

        saveAsync(clan);

        messageManager.send(kicker, "clan.kick-success", "{name}", targetName);

        Player targetPlayer = Bukkit.getPlayer(targetUuid);
        if (targetPlayer != null && targetPlayer.isOnline()) {
            messageManager.send(targetPlayer, "clan.kicked", "{tag}", clan.getTag());
        }
    }

    public void promoteMember(Player promoter, String targetName) {
        UUID promoterUuid = promoter.getUniqueId();
        Optional<Clan> optClan = getPlayerClan(promoterUuid);

        if (optClan.isEmpty()) {
            messageManager.send(promoter, "clan.not-in-clan");
            return;
        }

        Clan clan = optClan.get();
        ClanMember promoterMember = clan.getMembers().get(promoterUuid);

        if (promoterMember == null) {
            messageManager.send(promoter, "clan.not-in-clan");
            return;
        }

        if (!PermissionUtil.canPromote(promoterMember.getRole())) {
            messageManager.send(promoter, "clan.no-permission");
            return;
        }

        Optional<Map.Entry<UUID, ClanMember>> targetEntry = findMemberByName(clan, targetName);

        if (targetEntry.isEmpty()) {
            messageManager.send(promoter, "clan.member-not-found", "{name}", targetName);
            return;
        }

        UUID targetUuid = targetEntry.get().getKey();
        ClanMember targetMember = targetEntry.get().getValue();

        if (!promoterMember.getRole().isHigherThan(targetMember.getRole())) {
            messageManager.send(promoter, "clan.no-permission");
            return;
        }

        ClanRole newRole = targetMember.getRole().promote();

        if (newRole == null) {
            messageManager.send(promoter, "clan.cannot-promote-further", "{name}", targetName);
            return;
        }

        // If promoting to LIDER, transfer leadership: demote current leader to SUBLIDER
        if (newRole == ClanRole.LIDER) {
            promoterMember.setRole(ClanRole.SUBLIDER);
        }

        targetMember.setRole(newRole);

        saveAsync(clan);

        messageManager.send(promoter, "clan.promote-success",
                "{name}", targetName,
                "{role}", newRole.getDisplayName());

        Player targetPlayer = Bukkit.getPlayer(targetUuid);
        if (targetPlayer != null && targetPlayer.isOnline()) {
            messageManager.send(targetPlayer, "clan.promoted",
                    "{role}", newRole.getDisplayName());
        }
    }

    public void demoteMember(Player demoter, String targetName) {
        UUID demoterUuid = demoter.getUniqueId();
        Optional<Clan> optClan = getPlayerClan(demoterUuid);

        if (optClan.isEmpty()) {
            messageManager.send(demoter, "clan.not-in-clan");
            return;
        }

        Clan clan = optClan.get();
        ClanMember demoterMember = clan.getMembers().get(demoterUuid);

        if (demoterMember == null) {
            messageManager.send(demoter, "clan.not-in-clan");
            return;
        }

        if (!PermissionUtil.canDemote(demoterMember.getRole())) {
            messageManager.send(demoter, "clan.no-permission");
            return;
        }

        Optional<Map.Entry<UUID, ClanMember>> targetEntry = findMemberByName(clan, targetName);

        if (targetEntry.isEmpty()) {
            messageManager.send(demoter, "clan.member-not-found", "{name}", targetName);
            return;
        }

        UUID targetUuid = targetEntry.get().getKey();
        ClanMember targetMember = targetEntry.get().getValue();

        if (targetMember.getRole() == ClanRole.LIDER) {
            messageManager.send(demoter, "clan.cannot-demote-leader");
            return;
        }

        if (!demoterMember.getRole().isHigherThan(targetMember.getRole())) {
            messageManager.send(demoter, "clan.no-permission");
            return;
        }

        ClanRole newRole = targetMember.getRole().demote();

        if (newRole == null) {
            messageManager.send(demoter, "clan.cannot-demote-further", "{name}", targetName);
            return;
        }

        targetMember.setRole(newRole);

        saveAsync(clan);

        messageManager.send(demoter, "clan.demote-success",
                "{name}", targetName,
                "{role}", newRole.getDisplayName());

        Player targetPlayer = Bukkit.getPlayer(targetUuid);
        if (targetPlayer != null && targetPlayer.isOnline()) {
            messageManager.send(targetPlayer, "clan.demoted",
                    "{role}", newRole.getDisplayName());
        }
    }

    public void leaveClan(Player player) {
        UUID playerUuid = player.getUniqueId();
        Optional<Clan> optClan = getPlayerClan(playerUuid);

        if (optClan.isEmpty()) {
            messageManager.send(player, "clan.not-in-clan");
            return;
        }

        Clan clan = optClan.get();
        ClanMember member = clan.getMembers().get(playerUuid);

        if (member == null) {
            messageManager.send(player, "clan.not-in-clan");
            return;
        }

        if (member.getRole() == ClanRole.LIDER) {
            if (clan.getMemberCount() == 1) {
                disbandClan(player);
                return;
            }
            messageManager.send(player, "clan.leader-must-transfer");
            return;
        }

        clan.removeMember(playerUuid);
        playerIndex.remove(playerUuid);

        saveAsync(clan);

        messageManager.broadcast(clan.getMembers().keySet(), "clan.member-left",
                "{name}", player.getName());
        messageManager.send(player, "clan.leave-success", "{tag}", clan.getTag());
    }

    public Component getClanInfo(Clan clan) {
        Component info = Component.empty();

        // Tag
        info = info.append(messageManager.get("clan.info.header", "{tag}", clan.getTag()));
        info = info.append(Component.newline());

        // Member count
        info = info.append(messageManager.get("clan.info.members",
                "{count}", String.valueOf(clan.getMemberCount())));
        info = info.append(Component.newline());

        // Stats
        info = info.append(messageManager.get("clan.info.kills",
                "{kills}", String.valueOf(clan.getStats().getKills())));
        info = info.append(Component.newline());

        info = info.append(messageManager.get("clan.info.deaths",
                "{deaths}", String.valueOf(clan.getStats().getDeaths())));
        info = info.append(Component.newline());

        info = info.append(messageManager.get("clan.info.kdr",
                "{kdr}", String.format("%.2f", clan.getStats().getKdr())));
        info = info.append(Component.newline());

        info = info.append(messageManager.get("clan.info.bases-raided",
                "{bases}", String.valueOf(clan.getStats().getBasesRaided())));
        info = info.append(Component.newline());

        // Members with roles
        info = info.append(messageManager.get("clan.info.member-list-header"));
        info = info.append(Component.newline());

        for (Map.Entry<UUID, ClanMember> entry : clan.getMembers().entrySet()) {
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(entry.getKey());
            String name = offlinePlayer.getName() != null ? offlinePlayer.getName() : entry.getKey().toString();
            String role = entry.getValue().getRole().getDisplayName();

            info = info.append(messageManager.get("clan.info.member-entry",
                    "{name}", name,
                    "{role}", role));
            info = info.append(Component.newline());
        }

        // Allies
        if (!clan.getAllies().isEmpty()) {
            StringBuilder alliesTags = new StringBuilder();
            for (UUID allyId : clan.getAllies()) {
                clanCache.get(allyId).ifPresent(ally -> {
                    if (alliesTags.length() > 0) {
                        alliesTags.append(", ");
                    }
                    alliesTags.append(ally.getTag());
                });
            }
            info = info.append(messageManager.get("clan.info.allies", "{allies}", alliesTags.toString()));
            info = info.append(Component.newline());
        }

        // PvP status
        String pvpStatus = clan.isPvpEnabled() ? "ON" : "OFF";
        info = info.append(messageManager.get("clan.info.pvp", "{status}", pvpStatus));
        info = info.append(Component.newline());

        // Base status
        String baseStatus = clan.getBase() != null ? "SET" : "NOT SET";
        info = info.append(messageManager.get("clan.info.base", "{status}", baseStatus));

        return info;
    }

    public Optional<Clan> getPlayerClan(UUID playerUuid) {
        return playerIndex.getClanId(playerUuid)
                .flatMap(clanCache::get);
    }

    public Optional<Map.Entry<UUID, ClanMember>> findMemberByName(Clan clan, String name) {
        for (Map.Entry<UUID, ClanMember> entry : clan.getMembers().entrySet()) {
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(entry.getKey());
            if (offlinePlayer.getName() != null && offlinePlayer.getName().equalsIgnoreCase(name)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    private void saveAsync(Clan clan) {
        clan.markDirty();
        SchedulerUtil.runAsync(plugin, () -> clanRepository.saveClan(clan));
    }
}
