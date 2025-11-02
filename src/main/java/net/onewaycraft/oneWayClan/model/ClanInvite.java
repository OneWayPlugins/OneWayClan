package net.onewaycraft.oneWayClan.model;

import java.util.UUID;

public class ClanInvite {

    private final UUID inviterUuid;
    private final UUID targetUuid;
    private final UUID clanId;
    private final String clanTag;
    private final long expiresAt;

    public ClanInvite(UUID inviterUuid, UUID targetUuid, UUID clanId, String clanTag, long expiresAt) {
        this.inviterUuid = inviterUuid;
        this.targetUuid = targetUuid;
        this.clanId = clanId;
        this.clanTag = clanTag;
        this.expiresAt = expiresAt;
    }

    public UUID getInviterUuid() { return inviterUuid; }
    public UUID getTargetUuid() { return targetUuid; }
    public UUID getClanId() { return clanId; }
    public String getClanTag() { return clanTag; }
    public long getExpiresAt() { return expiresAt; }

    public boolean isExpired() {
        return System.currentTimeMillis() > expiresAt;
    }
}
