package net.onewaycraft.oneWayClan.storage;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.model.ClanStats;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Type;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ClanRepository {

    private static final Gson GSON = new Gson();
    private static final Type BANNER_PATTERN_TYPE = new TypeToken<List<Map<String, String>>>() {}.getType();

    private final JavaPlugin plugin;
    private final DatabaseManager databaseManager;

    public ClanRepository(JavaPlugin plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    // -------------------------------------------------------
    // Load all clans, members, allies and chat allies into caches
    // -------------------------------------------------------

    public void loadAll(ClanCache clanCache, PlayerIndex playerIndex) {
        clanCache.clear();
        playerIndex.clear();

        try (Connection connection = databaseManager.getConnection()) {
            loadClans(connection, clanCache);
            loadMembers(connection, clanCache, playerIndex);
            loadAllies(connection, clanCache);
            loadChatAllies(connection, clanCache);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load clans from database: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void loadClans(Connection connection, ClanCache clanCache) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM clans");
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                UUID id = UUID.fromString(rs.getString("id"));
                String tag = rs.getString("tag");
                long createdAt = rs.getLong("created_at");
                boolean pvpEnabled = rs.getBoolean("pvp_enabled");

                Clan clan = new Clan(id, tag, createdAt);
                clan.setPvpEnabled(pvpEnabled);

                // Load base if world is set
                String baseWorld = rs.getString("base_world");
                if (baseWorld != null && !baseWorld.isEmpty()) {
                    double baseX = rs.getDouble("base_x");
                    double baseY = rs.getDouble("base_y");
                    double baseZ = rs.getDouble("base_z");
                    float baseYaw = rs.getFloat("base_yaw");
                    float basePitch = rs.getFloat("base_pitch");
                    String bannerBaseColor = rs.getString("banner_base_color");
                    String bannerPatternsJson = rs.getString("banner_patterns");

                    List<Map<String, String>> bannerPatterns = null;
                    if (bannerPatternsJson != null && !bannerPatternsJson.isEmpty()) {
                        bannerPatterns = GSON.fromJson(bannerPatternsJson, BANNER_PATTERN_TYPE);
                    }

                    clan.setBase(new ClanBase(baseWorld, baseX, baseY, baseZ, baseYaw, basePitch,
                            bannerBaseColor, bannerPatterns));
                }

                // Load stats
                int kills = rs.getInt("kills");
                int deaths = rs.getInt("deaths");
                int basesRaided = rs.getInt("bases_raided");
                clan.setStats(new ClanStats(kills, deaths, basesRaided));

                clanCache.put(clan);
            }
        }
    }

    private void loadMembers(Connection connection, ClanCache clanCache, PlayerIndex playerIndex)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM clan_members");
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                UUID playerUuid = UUID.fromString(rs.getString("uuid"));
                UUID clanId = UUID.fromString(rs.getString("clan_id"));
                ClanRole role = ClanRole.fromString(rs.getString("role"));
                long joinedAt = rs.getLong("joined_at");

                if (role == null) {
                    plugin.getLogger().warning("Unknown role for member " + playerUuid + ", skipping.");
                    continue;
                }

                ClanMember member = new ClanMember(playerUuid, role, joinedAt);

                clanCache.get(clanId).ifPresent(clan -> {
                    clan.addMember(playerUuid, member);
                    playerIndex.set(playerUuid, clanId);
                });
            }
        }
    }

    private void loadAllies(Connection connection, ClanCache clanCache) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM clan_allies WHERE accepted = TRUE");
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                UUID clanId = UUID.fromString(rs.getString("clan_id"));
                UUID allyId = UUID.fromString(rs.getString("ally_id"));

                clanCache.get(clanId).ifPresent(clan -> clan.getAllies().add(allyId));
                clanCache.get(allyId).ifPresent(clan -> clan.getAllies().add(clanId));
            }
        }
    }

    private void loadChatAllies(Connection connection, ClanCache clanCache) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM clan_chat_allies");
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                UUID clanId = UUID.fromString(rs.getString("clan_id"));
                UUID allyId = UUID.fromString(rs.getString("ally_id"));

                clanCache.get(clanId).ifPresent(clan -> clan.getChatAllies().add(allyId));
            }
        }
    }

    // -------------------------------------------------------
    // Save a single clan (upsert approach: UPDATE then INSERT)
    // -------------------------------------------------------

    public void saveClan(Clan clan) {
        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                upsertClan(connection, clan);
                saveMembers(connection, clan);
                saveAllies(connection, clan);
                saveChatAllies(connection, clan);
                connection.commit();
                clan.cleanDirty();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to save clan " + clan.getTag() + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void upsertClan(Connection connection, Clan clan) throws SQLException {
        // Try UPDATE first
        String updateSql = """
                UPDATE clans SET tag = ?, created_at = ?, pvp_enabled = ?,
                    base_world = ?, base_x = ?, base_y = ?, base_z = ?,
                    base_yaw = ?, base_pitch = ?, banner_base_color = ?, banner_patterns = ?,
                    kills = ?, deaths = ?, bases_raided = ?
                WHERE id = ?""";

        int affected;
        try (PreparedStatement ps = connection.prepareStatement(updateSql)) {
            setClanParameters(ps, clan, 1);
            ps.setString(15, clan.getId().toString());
            affected = ps.executeUpdate();
        }

        // If no row was updated, INSERT
        if (affected == 0) {
            String insertSql = """
                    INSERT INTO clans (id, tag, created_at, pvp_enabled,
                        base_world, base_x, base_y, base_z,
                        base_yaw, base_pitch, banner_base_color, banner_patterns,
                        kills, deaths, bases_raided)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";

            try (PreparedStatement ps = connection.prepareStatement(insertSql)) {
                ps.setString(1, clan.getId().toString());
                setClanParameters(ps, clan, 2);
                ps.executeUpdate();
            }
        }
    }

    /**
     * Sets clan data parameters on a PreparedStatement starting at the given offset.
     * Fills 14 parameter slots: tag, created_at, pvp_enabled, base_world, base_x,
     * base_y, base_z, base_yaw, base_pitch, banner_base_color, banner_patterns,
     * kills, deaths, bases_raided.
     */
    private void setClanParameters(PreparedStatement ps, Clan clan, int offset) throws SQLException {
        ClanBase base = clan.getBase();
        ClanStats stats = clan.getStats();
        int i = offset;

        ps.setString(i++, clan.getTag());
        ps.setLong(i++, clan.getCreatedAt());
        ps.setBoolean(i++, clan.isPvpEnabled());

        if (base != null) {
            ps.setString(i++, base.getWorldName());
            ps.setDouble(i++, base.getX());
            ps.setDouble(i++, base.getY());
            ps.setDouble(i++, base.getZ());
            ps.setFloat(i++, base.getYaw());
            ps.setFloat(i++, base.getPitch());
            ps.setString(i++, base.getBannerBaseColor());
            ps.setString(i++, base.getBannerPatterns() != null
                    ? GSON.toJson(base.getBannerPatterns()) : null);
        } else {
            ps.setNull(i++, java.sql.Types.VARCHAR);
            ps.setNull(i++, java.sql.Types.DOUBLE);
            ps.setNull(i++, java.sql.Types.DOUBLE);
            ps.setNull(i++, java.sql.Types.DOUBLE);
            ps.setNull(i++, java.sql.Types.FLOAT);
            ps.setNull(i++, java.sql.Types.FLOAT);
            ps.setNull(i++, java.sql.Types.VARCHAR);
            ps.setNull(i++, java.sql.Types.VARCHAR);
        }

        ps.setInt(i++, stats.getKills());
        ps.setInt(i++, stats.getDeaths());
        ps.setInt(i, stats.getBasesRaided());
    }

    private void saveMembers(Connection connection, Clan clan) throws SQLException {
        // Delete existing members for this clan
        try (PreparedStatement ps = connection.prepareStatement(
                "DELETE FROM clan_members WHERE clan_id = ?")) {
            ps.setString(1, clan.getId().toString());
            ps.executeUpdate();
        }

        // Batch insert all current members
        if (clan.getMembers().isEmpty()) return;

        String sql = "INSERT INTO clan_members (uuid, clan_id, role, joined_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (Map.Entry<UUID, ClanMember> entry : clan.getMembers().entrySet()) {
                ClanMember member = entry.getValue();
                ps.setString(1, member.getUuid().toString());
                ps.setString(2, clan.getId().toString());
                ps.setString(3, member.getRole().name());
                ps.setLong(4, member.getJoinedAt());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void saveAllies(Connection connection, Clan clan) throws SQLException {
        // Delete existing ally records where this clan is the source
        try (PreparedStatement ps = connection.prepareStatement(
                "DELETE FROM clan_allies WHERE clan_id = ?")) {
            ps.setString(1, clan.getId().toString());
            ps.executeUpdate();
        }

        // Batch insert all current allies (accepted = true)
        if (clan.getAllies().isEmpty()) return;

        String sql = "INSERT INTO clan_allies (clan_id, ally_id, accepted) VALUES (?, ?, TRUE)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (UUID allyId : clan.getAllies()) {
                ps.setString(1, clan.getId().toString());
                ps.setString(2, allyId.toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void saveChatAllies(Connection connection, Clan clan) throws SQLException {
        // Delete existing chat ally records where this clan is the source
        try (PreparedStatement ps = connection.prepareStatement(
                "DELETE FROM clan_chat_allies WHERE clan_id = ?")) {
            ps.setString(1, clan.getId().toString());
            ps.executeUpdate();
        }

        // Batch insert all current chat allies
        if (clan.getChatAllies().isEmpty()) return;

        String sql = "INSERT INTO clan_chat_allies (clan_id, ally_id) VALUES (?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (UUID allyId : clan.getChatAllies()) {
                ps.setString(1, clan.getId().toString());
                ps.setString(2, allyId.toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    // -------------------------------------------------------
    // Delete a clan by ID (CASCADE handles related tables)
    // -------------------------------------------------------

    public void deleteClan(UUID clanId) {
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement ps = connection.prepareStatement("DELETE FROM clans WHERE id = ?")) {
            ps.setString(1, clanId.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to delete clan " + clanId + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    // -------------------------------------------------------
    // Save only dirty clans
    // -------------------------------------------------------

    public void saveAllDirty(ClanCache clanCache) {
        for (Clan clan : clanCache.getAll()) {
            if (clan.isDirty()) {
                saveClan(clan);
            }
        }
    }

    // -------------------------------------------------------
    // Save all clans unconditionally
    // -------------------------------------------------------

    public void saveAll(ClanCache clanCache) {
        for (Clan clan : clanCache.getAll()) {
            saveClan(clan);
        }
    }
}
