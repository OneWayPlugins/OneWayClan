package net.onewaycraft.oneWayClan.cache;

import net.onewaycraft.oneWayClan.model.ClanInvite;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class InviteCache {

    private final ConcurrentHashMap<UUID, ClanInvite> pendingInvites = new ConcurrentHashMap<>();
    private final long defaultExpirationMs;

    public InviteCache(long defaultExpirationMs) {
        this.defaultExpirationMs = defaultExpirationMs;
    }

    public void addInvite(ClanInvite invite) {
        pendingInvites.put(invite.getTargetUuid(), invite);
    }

    public Optional<ClanInvite> getInvite(UUID targetUuid) {
        ClanInvite invite = pendingInvites.get(targetUuid);
        if (invite == null) {
            return Optional.empty();
        }
        if (isExpired(invite)) {
            pendingInvites.remove(targetUuid);
            return Optional.empty();
        }
        return Optional.of(invite);
    }

    public void removeInvite(UUID targetUuid) {
        pendingInvites.remove(targetUuid);
    }

    public boolean hasInvite(UUID targetUuid) {
        ClanInvite invite = pendingInvites.get(targetUuid);
        if (invite == null) {
            return false;
        }
        if (isExpired(invite)) {
            pendingInvites.remove(targetUuid);
            return false;
        }
        return true;
    }

    /**
     * Removes every pending invite that points to the given clan (e.g. on disband).
     */
    public void removeInvitesForClan(UUID clanId) {
        pendingInvites.entrySet().removeIf(entry -> entry.getValue().getClanId().equals(clanId));
    }

    public void purgeExpired() {
        pendingInvites.entrySet().removeIf(entry -> isExpired(entry.getValue()));
    }

    private boolean isExpired(ClanInvite invite) {
        return invite.isExpired();
    }
}
