package net.onewaycraft.oneWayClan.model;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Clan {

    private final UUID id;
    private final String tag;
    private final long createdAt;
    private final Map<UUID, ClanMember> members;
    private ClanBase base;
    private ClanStats stats;
    private final Set<UUID> allies;
    private final Set<UUID> chatAllies;
    private boolean pvpEnabled;
    private String bannerBaseColor;
    private List<Map<String, String>> bannerPatterns;
    private volatile boolean dirty;

    public Clan(UUID id, String tag, long createdAt) {
        this(id, tag, createdAt, new ConcurrentHashMap<>(), null, new ClanStats(),
                ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet(), false);
    }

    public Clan(UUID id, String tag, long createdAt, Map<UUID, ClanMember> members, ClanBase base,
                ClanStats stats, Set<UUID> allies, Set<UUID> chatAllies, boolean pvpEnabled) {
        this.id = id;
        this.tag = tag;
        this.createdAt = createdAt;
        this.members = members instanceof ConcurrentHashMap ? members : new ConcurrentHashMap<>(members);
        this.base = base;
        this.stats = stats;
        this.allies = allies;
        this.chatAllies = chatAllies;
        this.pvpEnabled = pvpEnabled;
        this.dirty = false;
    }

    // --- Getters ---

    public UUID getId() { return id; }
    public String getTag() { return tag; }
    public long getCreatedAt() { return createdAt; }
    public Map<UUID, ClanMember> getMembers() { return members; }
    public ClanBase getBase() { return base; }
    public ClanStats getStats() { return stats; }
    public Set<UUID> getAllies() { return allies; }
    public Set<UUID> getChatAllies() { return chatAllies; }
    public boolean isPvpEnabled() { return pvpEnabled; }
    public String getBannerBaseColor() { return bannerBaseColor; }
    public List<Map<String, String>> getBannerPatterns() { return bannerPatterns; }

    // --- Setters ---

    public void setBase(ClanBase base) { this.base = base; }
    public void setStats(ClanStats stats) { this.stats = stats; }
    public void setPvpEnabled(boolean pvpEnabled) { this.pvpEnabled = pvpEnabled; }
    public void setBannerBaseColor(String bannerBaseColor) { this.bannerBaseColor = bannerBaseColor; }
    public void setBannerPatterns(List<Map<String, String>> bannerPatterns) { this.bannerPatterns = bannerPatterns; }

    // --- Dirty flag ---

    public void markDirty() { this.dirty = true; }
    public void cleanDirty() { this.dirty = false; }
    public boolean isDirty() { return dirty; }

    // --- Helper methods ---

    public Optional<ClanMember> getLeader() {
        return members.values().stream()
                .filter(m -> m.getRole() == ClanRole.LIDER)
                .findFirst();
    }

    public Optional<ClanMember> getMemberByUuid(UUID uuid) {
        return Optional.ofNullable(members.get(uuid));
    }

    public void addMember(UUID uuid, ClanMember member) {
        members.put(uuid, member);
    }

    public void removeMember(UUID uuid) {
        members.remove(uuid);
    }

    public boolean isMember(UUID uuid) {
        return members.containsKey(uuid);
    }

    public int getMemberCount() {
        return members.size();
    }
}
