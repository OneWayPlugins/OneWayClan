package net.onewaycraft.oneWayClan.model;

import java.util.UUID;

public class ClanMember {

    private final UUID uuid;
    private volatile ClanRole role;
    private final long joinedAt;

    public ClanMember(UUID uuid, ClanRole role, long joinedAt) {
        this.uuid = uuid;
        this.role = role;
        this.joinedAt = joinedAt;
    }

    public UUID getUuid() { return uuid; }
    public ClanRole getRole() { return role; }
    public long getJoinedAt() { return joinedAt; }

    public void setRole(ClanRole role) { this.role = role; }
}
