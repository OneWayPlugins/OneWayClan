package net.onewaycraft.oneWayClan.model;

public enum ClanRole {
    RECRUTA(0, "Recruta"),
    MEMBRO(1, "Membro"),
    SUBLIDER(2, "Sublider"),
    LIDER(3, "Lider");

    private final int level;
    private final String displayName;

    ClanRole(int level, String displayName) {
        this.level = level;
        this.displayName = displayName;
    }

    public int getLevel() { return level; }
    public String getDisplayName() { return displayName; }

    public boolean isAtLeast(ClanRole other) {
        return this.level >= other.level;
    }

    public boolean isHigherThan(ClanRole other) {
        return this.level > other.level;
    }

    public ClanRole promote() {
        return switch (this) {
            case RECRUTA -> MEMBRO;
            case MEMBRO -> SUBLIDER;
            case SUBLIDER -> LIDER;
            case LIDER -> null; // cannot promote further
        };
    }

    public ClanRole demote() {
        return switch (this) {
            case LIDER -> SUBLIDER;
            case SUBLIDER -> MEMBRO;
            case MEMBRO -> RECRUTA;
            case RECRUTA -> null; // cannot demote further
        };
    }

    public static ClanRole fromString(String name) {
        try {
            return valueOf(name.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
