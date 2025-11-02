package net.onewaycraft.oneWayClan.service;

import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.InviteCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanInvite;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ClanRepository;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Optional;
import java.util.UUID;

public class InviteService {

    private final InviteCache inviteCache;
    private final ClanCache clanCache;
    private final PlayerIndex playerIndex;
    private final ClanRepository clanRepository;
    private final ConfigManager configManager;
    private final MessageManager messageManager;
    private final JavaPlugin plugin;

    public InviteService(InviteCache inviteCache, ClanCache clanCache, PlayerIndex playerIndex,
                         ClanRepository clanRepository, ConfigManager configManager,
                         MessageManager messageManager, JavaPlugin plugin) {
        this.inviteCache = inviteCache;
        this.clanCache = clanCache;
        this.playerIndex = playerIndex;
        this.clanRepository = clanRepository;
        this.configManager = configManager;
        this.messageManager = messageManager;
        this.plugin = plugin;
    }

    public void sendInvite(Player inviter, String targetName) {
        UUID inviterUuid = inviter.getUniqueId();
        Optional<UUID> optClanId = playerIndex.getClanId(inviterUuid);

        if (optClanId.isEmpty()) {
            messageManager.send(inviter, "clan.not-in-clan");
            return;
        }

        Optional<Clan> optClan = clanCache.get(optClanId.get());

        if (optClan.isEmpty()) {
            messageManager.send(inviter, "clan.not-in-clan");
            return;
        }

        Clan clan = optClan.get();
        ClanMember inviterMember = clan.getMembers().get(inviterUuid);

        if (inviterMember == null || !PermissionUtil.canInvite(inviterMember.getRole())) {
            messageManager.send(inviter, "clan.no-permission");
            return;
        }

        if (clan.getMemberCount() >= configManager.getMaxMembers()) {
            messageManager.send(inviter, "clan.full");
            return;
        }

        Player target = Bukkit.getPlayer(targetName);

        if (target == null || !target.isOnline()) {
            messageManager.send(inviter, "clan.player-not-online", "{name}", targetName);
            return;
        }

        UUID targetUuid = target.getUniqueId();

        if (playerIndex.isInClan(targetUuid)) {
            messageManager.send(inviter, "clan.target-already-in-clan", "{name}", targetName);
            return;
        }

        if (inviteCache.hasInvite(targetUuid)) {
            Optional<ClanInvite> existingInvite = inviteCache.getInvite(targetUuid);
            if (existingInvite.isPresent() && existingInvite.get().getClanId().equals(clan.getId())) {
                messageManager.send(inviter, "clan.invite-already-sent", "{name}", targetName);
                return;
            }
        }

        long expiresAt = System.currentTimeMillis()
                + (configManager.getInviteExpirationSeconds() * 1000L);
        ClanInvite invite = new ClanInvite(inviterUuid, targetUuid, clan.getId(), clan.getTag(), expiresAt);
        inviteCache.addInvite(invite);

        messageManager.send(inviter, "clan.invite-sent", "{name}", targetName);

        messageManager.send(target, "clan.invite-received",
                "{tag}", clan.getTag(),
                "{inviter}", inviter.getName());

        // Send clickable accept/deny message
        target.sendMessage(messageManager.get("clan.invite-actions"));
    }

    public void acceptInvite(Player target) {
        UUID targetUuid = target.getUniqueId();
        Optional<ClanInvite> optInvite = inviteCache.getInvite(targetUuid);

        if (optInvite.isEmpty()) {
            messageManager.send(target, "clan.no-pending-invite");
            return;
        }

        ClanInvite invite = optInvite.get();

        if (invite.isExpired()) {
            inviteCache.removeInvite(targetUuid);
            messageManager.send(target, "clan.invite-expired");
            return;
        }

        Optional<Clan> optClan = clanCache.get(invite.getClanId());

        if (optClan.isEmpty()) {
            inviteCache.removeInvite(targetUuid);
            messageManager.send(target, "clan.clan-no-longer-exists");
            return;
        }

        Clan clan = optClan.get();

        if (clan.getMemberCount() >= configManager.getMaxMembers()) {
            inviteCache.removeInvite(targetUuid);
            messageManager.send(target, "clan.full");
            return;
        }

        ClanMember newMember = new ClanMember(targetUuid, ClanRole.RECRUTA, System.currentTimeMillis());
        clan.addMember(targetUuid, newMember);
        playerIndex.set(targetUuid, clan.getId());

        inviteCache.removeInvite(targetUuid);

        saveAsync(clan);

        messageManager.broadcast(clan.getMembers().keySet(), "clan.member-joined",
                "{name}", target.getName());
        messageManager.send(target, "clan.join-success", "{tag}", clan.getTag());
    }

    public void denyInvite(Player target) {
        UUID targetUuid = target.getUniqueId();
        Optional<ClanInvite> optInvite = inviteCache.getInvite(targetUuid);

        if (optInvite.isEmpty()) {
            messageManager.send(target, "clan.no-pending-invite");
            return;
        }

        ClanInvite invite = optInvite.get();
        inviteCache.removeInvite(targetUuid);

        messageManager.send(target, "clan.invite-denied", "{tag}", invite.getClanTag());

        Player inviter = Bukkit.getPlayer(invite.getInviterUuid());
        if (inviter != null && inviter.isOnline()) {
            messageManager.send(inviter, "clan.invite-was-denied",
                    "{name}", target.getName());
        }
    }

    private void saveAsync(Clan clan) {
        clan.markDirty();
        SchedulerUtil.runAsync(plugin, () -> clanRepository.saveClan(clan));
    }
}
