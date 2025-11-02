package net.onewaycraft.oneWayClan.cache;

import net.onewaycraft.oneWayClan.model.Clan;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ClanCache {

    private final ConcurrentHashMap<UUID, Clan> clansById = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, UUID> tagToId = new ConcurrentHashMap<>();

    public Optional<Clan> get(UUID id) {
        return Optional.ofNullable(clansById.get(id));
    }

    public Optional<Clan> getByTag(String tag) {
        UUID id = tagToId.get(tag);
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(clansById.get(id));
    }

    public void put(Clan clan) {
        clansById.put(clan.getId(), clan);
        tagToId.put(clan.getTag(), clan.getId());
    }

    public void remove(UUID id) {
        Clan clan = clansById.remove(id);
        if (clan != null) {
            tagToId.remove(clan.getTag());
        }
    }

    public boolean exists(UUID id) {
        return clansById.containsKey(id);
    }

    public boolean existsByTag(String tag) {
        return tagToId.containsKey(tag);
    }

    public Collection<Clan> getAll() {
        return clansById.values();
    }

    public Set<String> getAllTags() {
        return tagToId.keySet();
    }

    public void clear() {
        clansById.clear();
        tagToId.clear();
    }
}
