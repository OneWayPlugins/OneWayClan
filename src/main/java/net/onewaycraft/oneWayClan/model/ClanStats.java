package net.onewaycraft.oneWayClan.model;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Clan statistics. Counters are atomic because on Folia kills, deaths and raids
 * are recorded concurrently from different region threads.
 */
public class ClanStats {

    private final AtomicInteger kills;
    private final AtomicInteger deaths;
    private final AtomicInteger basesRaided;

    public ClanStats() {
        this(0, 0, 0);
    }

    public ClanStats(int kills, int deaths, int basesRaided) {
        this.kills = new AtomicInteger(kills);
        this.deaths = new AtomicInteger(deaths);
        this.basesRaided = new AtomicInteger(basesRaided);
    }

    public int getKills() { return kills.get(); }
    public int getDeaths() { return deaths.get(); }
    public int getBasesRaided() { return basesRaided.get(); }

    public void incrementKills() { kills.incrementAndGet(); }
    public void incrementDeaths() { deaths.incrementAndGet(); }
    public void incrementBasesRaided() { basesRaided.incrementAndGet(); }

    public double getKdr() {
        int k = getKills();
        int d = getDeaths();
        if (d == 0) return k;
        return (double) k / d;
    }
}
