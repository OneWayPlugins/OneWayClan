package net.onewaycraft.oneWayClan.cache;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class PlayerIndex {

    private final ConcurrentHashMap<UUID, UUID> index = new ConcurrentHashMap<>();

    public Optional<UUID> getClanId(UUID playerUuid) {
        return Optional.ofNullable(index.get(playerUuid));
    }

    public void set(UUID playerUuid, UUID clanId) {
        index.compute(playerUuid, (key, existing) -> clanId);
    }

    public void remove(UUID playerUuid) {
        index.remove(playerUuid);
    }

    public boolean isInClan(UUID playerUuid) {
        return index.containsKey(playerUuid);
    }

    public Set<UUID> getPlayersInClan(UUID clanId) {
        return index.entrySet().stream()
                .filter(entry -> entry.getValue().equals(clanId))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    public void clear() {
        index.clear();
    }

    public Map<UUID, UUID> getAll() {
        return Collections.unmodifiableMap(index);
    }
}
