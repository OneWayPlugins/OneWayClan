package net.onewaycraft.oneWayClan.service;

import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.storage.ClanRepository;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Optional;
import java.util.UUID;

public class PvpService {

    private final ClanCache clanCache;
    private final PlayerIndex playerIndex;
    private final ClanRepository clanRepository;
    private final MessageManager messageManager;
    private final JavaPlugin plugin;

    public PvpService(ClanCache clanCache, PlayerIndex playerIndex, ClanRepository clanRepository,
                      MessageManager messageManager, JavaPlugin plugin) {
        this.clanCache = clanCache;
        this.playerIndex = playerIndex;
        this.clanRepository = clanRepository;
        this.messageManager = messageManager;
        this.plugin = plugin;
    }

    public boolean canDamage(Player attacker, Player victim) {
        UUID attackerUuid = attacker.getUniqueId();
        UUID victimUuid = victim.getUniqueId();

        Optional<UUID> attackerClanId = playerIndex.getClanId(attackerUuid);
        Optional<UUID> victimClanId = playerIndex.getClanId(victimUuid);

        // If either player is not in a clan, allow damage
        if (attackerClanId.isEmpty() || victimClanId.isEmpty()) {
            return true;
        }

        // Same clan
        if (attackerClanId.get().equals(victimClanId.get())) {
            Optional<Clan> optClan = clanCache.get(attackerClanId.get());
            if (optClan.isEmpty()) return true;
            return optClan.get().isPvpEnabled();
        }

        // Different clans - check if allies
        Optional<Clan> optAttackerClan = clanCache.get(attackerClanId.get());
        Optional<Clan> optVictimClan = clanCache.get(victimClanId.get());

        if (optAttackerClan.isEmpty() || optVictimClan.isEmpty()) {
            return true;
        }

        Clan attackerClan = optAttackerClan.get();
        Clan victimClan = optVictimClan.get();

        if (attackerClan.getAllies().contains(victimClan.getId())) {
            // Allied clans: if EITHER clan has PvP disabled, block the damage.
            // A clan with PvP OFF cannot hit nor be hit by allies.
            if (!attackerClan.isPvpEnabled() || !victimClan.isPvpEnabled()) {
                return false;
            }
            return true;
        }

        // Not in the same clan and not allies - allow damage
        return true;
    }

    public boolean togglePvp(Player player) {
        UUID playerUuid = player.getUniqueId();
        Optional<UUID> optClanId = playerIndex.getClanId(playerUuid);

        if (optClanId.isEmpty()) {
            messageManager.send(player, "clan.not-in-clan");
            return false;
        }

        Optional<Clan> optClan = clanCache.get(optClanId.get());
        if (optClan.isEmpty()) {
            messageManager.send(player, "clan.not-in-clan");
            return false;
        }

        Clan clan = optClan.get();
        ClanMember member = clan.getMembers().get(playerUuid);

        if (member == null || !PermissionUtil.canTogglePvp(member.getRole())) {
            messageManager.send(player, "clan.no-permission");
            return clan.isPvpEnabled();
        }

        boolean newState = !clan.isPvpEnabled();
        clan.setPvpEnabled(newState);

        clan.markDirty();
        SchedulerUtil.runAsync(plugin, () -> clanRepository.saveClan(clan));

        String status = newState ? "ON" : "OFF";
        messageManager.broadcast(clan.getMembers().keySet(), "clan.pvp-toggled",
                "{status}", status);

        return newState;
    }
}
