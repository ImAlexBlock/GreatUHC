package io.github.greatericontop.greatuhc.storage;

/*
 * Copyright (C) 2023-present greateric.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty  of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.greatericontop.greatuhc.GreatUHCMain;

import java.io.File;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Connection pool and write executor. Every query except {@link #loadAllRatings()} at startup runs on
 * {@link #executor()}, which never touches the Bukkit API.
 */
public class Database {

    /** Bumped when the tables change shape. */
    private static final int SCHEMA_VERSION = 2;

    public enum Dialect {
        SQLITE, MYSQL, POSTGRESQL
    }

    private final GreatUHCMain plugin;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "GreatUHC-Storage");
        thread.setDaemon(true);
        return thread;
    });

    private HikariDataSource dataSource;
    private Dialect dialect = Dialect.SQLITE;

    public Database(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public ExecutorService executor() {
        return executor;
    }

    public Dialect getDialect() {
        return dialect;
    }

    public void connect() {
        String type = plugin.getConfig().getString("database.type", "sqlite");
        dialect = switch (type == null ? "sqlite" : type.toLowerCase()) {
            case "mysql" -> Dialect.MYSQL;
            case "postgresql", "postgres" -> Dialect.POSTGRESQL;
            default -> Dialect.SQLITE;
        };
        HikariConfig config = new HikariConfig();
        config.setPoolName("GreatUHC");
        switch (dialect) {
            case SQLITE -> {
                File file = new File(plugin.getDataFolder(), plugin.getConfig().getString("database.sqlite_file", "greatuhc.db"));
                File parent = file.getParentFile();
                if (parent != null) {
                    parent.mkdirs();
                }
                config.setDriverClassName("org.sqlite.JDBC");
                config.setJdbcUrl("jdbc:sqlite:" + file.getAbsolutePath());
                // SQLite allows a single writer; a bigger pool only causes SQLITE_BUSY.
                config.setMaximumPoolSize(1);
            }
            case MYSQL -> {
                config.setDriverClassName("com.mysql.cj.jdbc.Driver");
                config.setJdbcUrl("jdbc:mysql://%s:%d/%s?useSSL=false&characterEncoding=utf8&allowPublicKeyRetrieval=true".formatted(
                        plugin.getConfig().getString("database.host", "127.0.0.1"),
                        plugin.getConfig().getInt("database.port", 3306),
                        plugin.getConfig().getString("database.name", "greatuhc")));
                config.setUsername(plugin.getConfig().getString("database.user", "root"));
                config.setPassword(plugin.getConfig().getString("database.password", ""));
                config.setMaximumPoolSize(Math.max(1, plugin.getConfig().getInt("database.pool_size", 4)));
            }
            case POSTGRESQL -> {
                config.setDriverClassName("org.postgresql.Driver");
                config.setJdbcUrl("jdbc:postgresql://%s:%d/%s".formatted(
                        plugin.getConfig().getString("database.host", "127.0.0.1"),
                        plugin.getConfig().getInt("database.port", 5432),
                        plugin.getConfig().getString("database.name", "greatuhc")));
                config.setUsername(plugin.getConfig().getString("database.user", "root"));
                config.setPassword(plugin.getConfig().getString("database.password", ""));
                config.setMaximumPoolSize(Math.max(1, plugin.getConfig().getInt("database.pool_size", 4)));
            }
        }
        config.setConnectionTimeout(10_000L);
        dataSource = new HikariDataSource(config);
        plugin.console(Level.INFO, plugin.i18n.trText("console.db_connected", dialect));
        createSchema();
    }

    public void close() {
        executor.shutdown();
        try {
            executor.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (dataSource != null) {
            dataSource.close();
        }
    }

    public Connection connection() throws SQLException {
        return dataSource.getConnection();
    }

    /** Runs work on the storage thread, logging failures instead of losing them. */
    public void run(Runnable work) {
        executor.execute(() -> {
            try {
                work.run();
            } catch (Exception e) {
                String consoleMessage = plugin.i18n.trText("console.storage_task_failed");
                plugin.console(Level.SEVERE, consoleMessage);
                plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
            }
        });
    }

    private void createSchema() {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS schema_version (
                        version INT NOT NULL
                    )""");
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS uhc_player (
                        uuid VARCHAR(36) PRIMARY KEY,
                        name VARCHAR(32) NOT NULL,
                        first_seen BIGINT NOT NULL,
                        last_seen BIGINT NOT NULL
                    )""");
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS uhc_stats (
                        uuid VARCHAR(36) PRIMARY KEY,
                        games INT NOT NULL DEFAULT 0,
                        wins INT NOT NULL DEFAULT 0,
                        kills INT NOT NULL DEFAULT 0,
                        deaths INT NOT NULL DEFAULT 0,
                        damage_dealt DOUBLE NOT NULL DEFAULT 0,
                        damage_taken DOUBLE NOT NULL DEFAULT 0,
                        golden_heads_eaten INT NOT NULL DEFAULT 0,
                        ultimates_crafted INT NOT NULL DEFAULT 0,
                        extra_ultimates_crafted INT NOT NULL DEFAULT 0,
                        mobs_killed INT NOT NULL DEFAULT 0,
                        ores_mined INT NOT NULL DEFAULT 0,
                        rating DOUBLE NOT NULL DEFAULT 1500,
                        rating_rd DOUBLE NOT NULL DEFAULT 350,
                        peak_rating DOUBLE NOT NULL DEFAULT 0,
                        last_rd_decay BIGINT NOT NULL DEFAULT 0,
                        play_ticks BIGINT NOT NULL DEFAULT 0
                    )""");
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS uhc_match (
                        id %s,
                        started BIGINT NOT NULL,
                        ended BIGINT NOT NULL,
                        players INT NOT NULL,
                        winner_uuid VARCHAR(36),
                        winner_uuids VARCHAR(255),
                        modifies VARCHAR(255) NOT NULL DEFAULT '',
                        duration_ticks INT NOT NULL DEFAULT 0
                    )""".formatted(switch (dialect) {
                case SQLITE -> "INTEGER PRIMARY KEY AUTOINCREMENT";
                case MYSQL -> "BIGINT AUTO_INCREMENT PRIMARY KEY";
                case POSTGRESQL -> "BIGSERIAL PRIMARY KEY";
            }));
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS uhc_match_player (
                        match_id BIGINT NOT NULL,
                        uuid VARCHAR(36) NOT NULL,
                        kit VARCHAR(32) NOT NULL DEFAULT '',
                        kills INT NOT NULL DEFAULT 0,
                        damage_dealt DOUBLE NOT NULL DEFAULT 0,
                        damage_taken DOUBLE NOT NULL DEFAULT 0,
                        placement INT NOT NULL DEFAULT 0,
                        rating_delta DOUBLE NOT NULL DEFAULT 0,
                        rating_before DOUBLE NOT NULL DEFAULT 1500,
                        PRIMARY KEY (match_id, uuid)
                    )""");
            int installed = 0;
            try (Statement versionStatement = connection.createStatement();
                 var rows = versionStatement.executeQuery("SELECT version FROM schema_version")) {
                if (rows.next()) {
                    installed = rows.getInt("version");
                }
            }
            if (installed == 0) {
                statement.executeUpdate("INSERT INTO schema_version (version) VALUES (" + SCHEMA_VERSION + ")");
            } else if (installed > SCHEMA_VERSION) {
                plugin.console(Level.SEVERE, plugin.i18n.trText("console.schema_newer", installed, SCHEMA_VERSION));
            } else if (installed < SCHEMA_VERSION) {
                upgrade(statement, installed);
                statement.executeUpdate("UPDATE schema_version SET version = " + SCHEMA_VERSION);
            }
        } catch (SQLException e) {
            String consoleMessage = plugin.i18n.trText("console.schema_create_failed");
            plugin.console(Level.SEVERE, consoleMessage);
            plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
        }
    }
    /**
     * Column additions for databases created by an older plugin. {@code CREATE TABLE IF NOT EXISTS} never
     * touches an existing table, so every new column needs an explicit {@code ALTER TABLE}.
     */
    private void upgrade(Statement statement, int installed) throws SQLException {
        if (installed < 2) {
            // Teams: one match can have several winners. winner_uuid keeps the first one for old readers.
            addColumn(statement, "uhc_match", "winner_uuids", "VARCHAR(255)");
        }
    }

    private void addColumn(Statement statement, String table, String column, String type) throws SQLException {
        try {
            statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        } catch (SQLException e) {
            // Already present (a partially applied upgrade, or a hand-edited schema): keep going.
            plugin.getLogger().log(Level.FINE, "column " + table + "." + column + " already exists", e);
        }
    }
}
