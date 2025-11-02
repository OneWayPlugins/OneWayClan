package net.onewaycraft.oneWayClan.service;

import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ClanRepository;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AllianceService {

    private final ClanCache clanCache;
    private final ClanRepository clanRepository;
    private final MessageManager messageManager;
    private final JavaPlugin plugin;

    /** Maps requesting clan ID -> target clan ID */
    private final ConcurrentHashMap<UUID, UUID> pendingRequests = new ConcurrentHashMap<>();

    public AllianceService(ClanCache clanCache, ClanRepository clanRepository,
                           MessageManager messageManager, JavaPlugin plugin) {
        this.clanCache = clanCache;
        this.clanRepository = clanRepository;
        this.messageManager = messageManager;
        this.plugin = plugin;
    }

    public void requestAlliance(Player requester, String targetTag) {
        UUID requesterUuid = requester.getUniqueId();

        Clan requesterClan = findPlayerClan(requester);
        if (requesterClan == null) return;

        ClanMember requesterMember = requesterClan.getMembers().get(requesterUuid);
        if (requesterMember == null || !PermissionUtil.canManageAlliance(requesterMember.getRole())) {
            messageManager.send(requester, "clan.no-permission");
            return;
        }

        Optional<Clan> optTarget = clanCache.getByTag(targetTag);
        if (optTarget.isEmpty()) {
            messageManager.send(requester, "alliance.clan-not-found", "{tag}", targetTag);
            return;
        }

        Clan targetClan = optTarget.get();

        if (requesterClan.getId().equals(targetClan.getId())) {
            messageManager.send(requester, "alliance.cannot-ally-self");
            return;
        }

        if (requesterClan.getAllies().contains(targetClan.getId())) {
            messageManager.send(requester, "alliance.already-allies", "{tag}", targetTag);
            return;
        }

        if (pendingRequests.containsKey(requesterClan.getId())) {
            messageManager.send(requester, "alliance.request-already-pending");
            return;
        }

        pendingRequests.put(requesterClan.getId(), targetClan.getId());

        messageManager.broadcast(requesterClan.getMembers().keySet(), "alliance.request-sent",
                "{tag}", targetTag);

        // Notify target clan's leaders and subleaders if online
        for (Map.Entry<UUID, ClanMember> entry : targetClan.getMembers().entrySet()) {
            if (entry.getValue().getRole().isAtLeast(ClanRole.SUBLIDER)) {
                Player targetPlayer = Bukkit.getPlayer(entry.getKey());
                if (targetPlayer != null && targetPlayer.isOnline()) {
                    messageManager.send(targetPlayer, "alliance.request-received",
                            "{tag}", requesterClan.getTag());
                    targetPlayer.sendMessage(messageManager.get("alliance.request-actions"));
                }
            }
        }
    }

    public void acceptAlliance(Player acceptor) {
        Clan acceptorClan = findPlayerClan(acceptor);
        if (acceptorClan == null) return;

        ClanMember acceptorMember = acceptorClan.getMembers().get(acceptor.getUniqueId());
        if (acceptorMember == null || !PermissionUtil.canManageAlliance(acceptorMember.getRole())) {
            messageManager.send(acceptor, "clan.no-permission");
            return;
        }

        // Find pending request targeting this clan
        UUID requestingClanId = null;
        for (Map.Entry<UUID, UUID> entry : pendingRequests.entrySet()) {
            if (entry.getValue().equals(acceptorClan.getId())) {
                requestingClanId = entry.getKey();
                break;
            }
        }

        if (requestingClanId == null) {
            messageManager.send(acceptor, "alliance.no-pending-request");
            return;
        }

        Optional<Clan> optRequestingClan = clanCache.get(requestingClanId);
        if (optRequestingClan.isEmpty()) {
            pendingRequests.remove(requestingClanId);
            messageManager.send(acceptor, "alliance.clan-no-longer-exists");
            return;
        }

        Clan requestingClan = optRequestingClan.get();

        // Add each to the other's allies set
        requestingClan.getAllies().add(acceptorClan.getId());
        acceptorClan.getAllies().add(requestingClan.getId());

        pendingRequests.remove(requestingClanId);

        saveAsync(requestingClan);
        saveAsync(acceptorClan);

        messageManager.broadcast(requestingClan.getMembers().keySet(), "alliance.formed",
                "{tag}", acceptorClan.getTag());
        messageManager.broadcast(acceptorClan.getMembers().keySet(), "alliance.formed",
                "{tag}", requestingClan.getTag());
    }

    public void denyAlliance(Player denier) {
        Clan denierClan = findPlayerClan(denier);
        if (denierClan == null) return;

        ClanMember denierMember = denierClan.getMembers().get(denier.getUniqueId());
        if (denierMember == null || !PermissionUtil.canManageAlliance(denierMember.getRole())) {
            messageManager.send(denier, "clan.no-permission");
            return;
        }

        // Find pending request targeting this clan
        UUID requestingClanId = null;
        Iterator<Map.Entry<UUID, UUID>> it = pendingRequests.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, UUID> entry = it.next();
            if (entry.getValue().equals(denierClan.getId())) {
                requestingClanId = entry.getKey();
                it.remove();
                break;
            }
        }

        if (requestingClanId == null) {
            messageManager.send(denier, "alliance.no-pending-request");
            return;
        }

        Optional<Clan> optRequestingClan = clanCache.get(requestingClanId);
        if (optRequestingClan.isPresent()) {
            Clan requestingClan = optRequestingClan.get();
            messageManager.broadcast(requestingClan.getMembers().keySet(), "alliance.request-denied",
                    "{tag}", denierClan.getTag());
        }

        messageManager.send(denier, "alliance.deny-success");
    }

    public void breakAlliance(Player breaker, String targetTag) {
        Clan breakerClan = findPlayerClan(breaker);
        if (breakerClan == null) return;

        ClanMember breakerMember = breakerClan.getMembers().get(breaker.getUniqueId());
        if (breakerMember == null || !PermissionUtil.canManageAlliance(breakerMember.getRole())) {
            messageManager.send(breaker, "clan.no-permission");
            return;
        }

        Optional<Clan> optTarget = clanCache.getByTag(targetTag);
        if (optTarget.isEmpty()) {
            messageManager.send(breaker, "alliance.clan-not-found", "{tag}", targetTag);
            return;
        }

        Clan targetClan = optTarget.get();

        if (!breakerClan.getAllies().contains(targetClan.getId())) {
            messageManager.send(breaker, "alliance.not-allies", "{tag}", targetTag);
            return;
        }

        // Remove from both clans' allies sets
        breakerClan.getAllies().remove(targetClan.getId());
        targetClan.getAllies().remove(breakerClan.getId());

        // Also remove from chatAllies if present
        breakerClan.getChatAllies().remove(targetClan.getId());
        targetClan.getChatAllies().remove(breakerClan.getId());

        saveAsync(breakerClan);
        saveAsync(targetClan);

        messageManager.broadcast(breakerClan.getMembers().keySet(), "alliance.broken",
                "{tag}", targetClan.getTag());
        messageManager.broadcast(targetClan.getMembers().keySet(), "alliance.broken",
                "{tag}", breakerClan.getTag());
    }

    private Clan findPlayerClan(Player player) {
        UUID playerUuid = player.getUniqueId();
        for (Clan clan : clanCache.getAll()) {
            if (clan.isMember(playerUuid)) {
                return clan;
            }
        }
        messageManager.send(player, "clan.not-in-clan");
        return null;
    }

    private void saveAsync(Clan clan) {
        clan.markDirty();
        SchedulerUtil.runAsync(plugin, () -> clanRepository.saveClan(clan));
    }
}
