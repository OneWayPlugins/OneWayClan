package net.onewaycraft.oneWayClan.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {

    private final JavaPlugin plugin;
    private final HikariDataSource dataSource;

    public DatabaseManager(JavaPlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;

        HikariConfig hikariConfig = new HikariConfig();
        String type = configManager.getDatabaseType();

        if (type.equalsIgnoreCase("H2")) {
            String h2File = configManager.getH2File();
            hikariConfig.setJdbcUrl("jdbc:h2:file:./plugins/OneWayClan/" + h2File + ";MODE=MySQL");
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

    public void createTables() {
        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {

            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS clans (
                        id VARCHAR(36) PRIMARY KEY,
                        tag VARCHAR(5) NOT NULL UNIQUE,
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

            plugin.getLogger().info("Database tables created successfully.");

        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to create database tables: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void shutdown() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            plugin.getLogger().info("Database connection pool shut down.");
        }
    }
}
