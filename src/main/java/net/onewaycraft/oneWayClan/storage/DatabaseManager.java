package net.onewaycraft.oneWayClan.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {

    /** Maximum tag length supported by the {@code clans.tag} column. */
    public static final int TAG_COLUMN_LENGTH = 16;

    /** Current schema version. Bump it and add a step in {@link #migrate} when the schema changes. */
    private static final int SCHEMA_VERSION = 1;

    private final JavaPlugin plugin;
    private final HikariDataSource dataSource;

    public DatabaseManager(JavaPlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;

        HikariConfig hikariConfig = new HikariConfig();
        String type = configManager.getDatabaseType();

        if (type.equalsIgnoreCase("H2")) {
            File dbFile = new File(plugin.getDataFolder(), configManager.getH2File());
            String path = dbFile.getAbsolutePath().replace(File.separatorChar, '/');
            hikariConfig.setJdbcUrl("jdbc:h2:file:" + path + ";MODE=MySQL");
            hikariConfig.setDriverClassName("org.h2.Driver");
            hikariConfig.setMaximumPoolSize(5);
            hikariConfig.setMinimumIdle(1);
            hikariConfig.setPoolName("OneWayClan-H2");
        } else if (type.equalsIgnoreCase("MySQL")) {
            String host = configManager.getMysqlHost();
            int port = configManager.getMysqlPort();
            String database = configManager.getMysqlDatabase();
            hikariConfig.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database
                    + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8");
            hikariConfig.setDriverClassName("com.mysql.cj.jdbc.Driver");
            hikariConfig.setUsername(configManager.getMysqlUsername());
            hikariConfig.setPassword(configManager.getMysqlPassword());
            hikariConfig.setMaximumPoolSize(configManager.getPoolMaxSize());
            hikariConfig.setMinimumIdle(configManager.getPoolMinIdle());
            hikariConfig.setConnectionTimeout(configManager.getPoolConnectionTimeout());
            hikariConfig.setIdleTimeout(configManager.getPoolIdleTimeout());
            hikariConfig.setMaxLifetime(configManager.getPoolMaxLifetime());
            hikariConfig.setPoolName("OneWayClan-MySQL");
        } else {
            throw new IllegalArgumentException("Unsupported database type: " + type);
        }

        this.dataSource = new HikariDataSource(hikariConfig);
        plugin.getLogger().info("Database connection pool initialized (" + type + ").");
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    /**
     * Creates the tables (if missing) and applies pending schema migrations.
     *
     * @return true on success; false if the database is unusable and the plugin should be disabled
     */
    public boolean createTables() {
        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {

            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS clans (
                        id VARCHAR(36) PRIMARY KEY,
                        tag VARCHAR(16) NOT NULL UNIQUE,
                        created_at BIGINT NOT NULL,
                        pvp_enabled BOOLEAN DEFAULT FALSE,
                        base_world VARCHAR(64),
                        base_x DOUBLE,
                        base_y DOUBLE,
                        base_z DOUBLE,
                        base_yaw FLOAT,
                        base_pitch FLOAT,
                        banner_base_color VARCHAR(20),
                        banner_patterns TEXT,
                        clan_banner_color VARCHAR(20),
                        clan_banner_patterns TEXT,
                        kills INT DEFAULT 0,
                        deaths INT DEFAULT 0,
                        bases_raided INT DEFAULT 0
                    )""");

            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS clan_members (
                        uuid VARCHAR(36) PRIMARY KEY,
                        clan_id VARCHAR(36) NOT NULL,
                        role VARCHAR(10) NOT NULL,
                        joined_at BIGINT NOT NULL,
                        FOREIGN KEY (clan_id) REFERENCES clans(id) ON DELETE CASCADE
                    )""");

            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS clan_allies (
                        clan_id VARCHAR(36) NOT NULL,
                        ally_id VARCHAR(36) NOT NULL,
                        accepted BOOLEAN DEFAULT FALSE,
                        PRIMARY KEY (clan_id, ally_id),
                        FOREIGN KEY (clan_id) REFERENCES clans(id) ON DELETE CASCADE,
                        FOREIGN KEY (ally_id) REFERENCES clans(id) ON DELETE CASCADE
                    )""");

            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS clan_chat_allies (
                        clan_id VARCHAR(36) NOT NULL,
                        ally_id VARCHAR(36) NOT NULL,
                        PRIMARY KEY (clan_id, ally_id),
                        FOREIGN KEY (clan_id) REFERENCES clans(id) ON DELETE CASCADE,
                        FOREIGN KEY (ally_id) REFERENCES clans(id) ON DELETE CASCADE
                    )""");

            statement.executeUpdate("CREATE TABLE IF NOT EXISTS clan_schema (version INT NOT NULL)");

            migrate(connection);

            plugin.getLogger().info("Database tables ready (schema v" + SCHEMA_VERSION + ").");
            return true;

        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to create database tables: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    private void migrate(Connection connection) throws SQLException {
        int version = readSchemaVersion(connection);

        if (version < 1) {
            // v1: the clan's own banner design gets its own columns (before, only the copy
            // stored with the base was persisted), and the tag column is widened so that a
            // configured max-length above 5 no longer makes every save fail.
            addColumnIfMissing(connection, "clans", "clan_banner_color", "VARCHAR(20)");
            addColumnIfMissing(connection, "clans", "clan_banner_patterns", "TEXT");
            try (Statement st = connection.createStatement()) {
                st.executeUpdate("ALTER TABLE clans MODIFY COLUMN tag VARCHAR(" + TAG_COLUMN_LENGTH + ") NOT NULL");
            }
            writeSchemaVersion(connection, 1);
            plugin.getLogger().info("Database migrated to schema v1.");
        }
    }

    private int readSchemaVersion(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT version FROM clan_schema");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt("version");
            }
        }
        try (PreparedStatement ps = connection.prepareStatement("INSERT INTO clan_schema (version) VALUES (0)")) {
            ps.executeUpdate();
        }
        return 0;
    }

    private void writeSchemaVersion(Connection connection, int version) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("UPDATE clan_schema SET version = ?")) {
            ps.setInt(1, version);
            ps.executeUpdate();
        }
    }

    private void addColumnIfMissing(Connection connection, String table, String column, String type)
            throws SQLException {
        // Portable probe: works on both H2 and MySQL regardless of identifier case rules.
        try (Statement st = connection.createStatement();
             ResultSet ignored = st.executeQuery("SELECT " + column + " FROM " + table + " WHERE 1 = 0")) {
            return;
        } catch (SQLException missing) {
            // column does not exist yet
        }
        try (Statement st = connection.createStatement()) {
            st.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }

    public void shutdown() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            plugin.getLogger().info("Database connection pool shut down.");
        }
    }
}
