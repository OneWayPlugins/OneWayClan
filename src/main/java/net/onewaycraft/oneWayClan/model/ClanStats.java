package net.onewaycraft.oneWayClan.model;

public class ClanStats {

    private int kills;
    private int deaths;
    private int basesRaided;

    public ClanStats() {
        this(0, 0, 0);
    }

    public ClanStats(int kills, int deaths, int basesRaided) {
        this.kills = kills;
        this.deaths = deaths;
        this.basesRaided = basesRaided;
    }

    public int getKills() { return kills; }
    public int getDeaths() { return deaths; }
    public int getBasesRaided() { return basesRaided; }

    public void incrementKills() { kills++; }
    public void incrementDeaths() { deaths++; }
    public void incrementBasesRaided() { basesRaided++; }

    public double getKdr() {
        if (deaths == 0) return (double) kills;
        return (double) kills / deaths;
    }
}
