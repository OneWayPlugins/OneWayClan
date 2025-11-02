package net.onewaycraft.oneWayClan.service;

import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.storage.ClanRepository;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Optional;
import java.util.UUID;

public class StatsService {

    private final ClanCache clanCache;
    private final PlayerIndex playerIndex;
    private final ClanRepository clanRepository;
    private final JavaPlugin plugin;

    public StatsService(ClanCache clanCache, PlayerIndex playerIndex,
                        ClanRepository clanRepository, JavaPlugin plugin) {
        this.clanCache = clanCache;
        this.playerIndex = playerIndex;
        this.clanRepository = clanRepository;
        this.plugin = plugin;
    }

    public void recordKill(UUID killerUuid) {
        Optional<UUID> optClanId = playerIndex.getClanId(killerUuid);
        if (optClanId.isEmpty()) return;

        Optional<Clan> optClan = clanCache.get(optClanId.get());
        if (optClan.isEmpty()) return;

        Clan clan = optClan.get();
        clan.getStats().incrementKills();
        clan.markDirty();
    }

    public void recordDeath(UUID deadUuid) {
        Optional<UUID> optClanId = playerIndex.getClanId(deadUuid);
        if (optClanId.isEmpty()) return;

        Optional<Clan> optClan = clanCache.get(optClanId.get());
        if (optClan.isEmpty()) return;

        Clan clan = optClan.get();
        clan.getStats().incrementDeaths();
        clan.markDirty();
    }

    public void recordRaid(Clan raiderClan, Clan victimClan) {
        raiderClan.getStats().incrementBasesRaided();
        raiderClan.markDirty();
        victimClan.markDirty();
    }
}
