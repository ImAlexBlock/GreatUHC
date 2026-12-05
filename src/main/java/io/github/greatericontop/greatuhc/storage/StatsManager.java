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

import io.github.greatericontop.greatuhc.GreatUHCMain;
import org.bukkit.Bukkit;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Player statistics and rating cache.
 *
 * <p>Reads are served from memory and never block. Every write happens on the {@link Database} executor, in one
 * transaction per match.
 */
public class StatsManager {

    private final GreatUHCMain plugin;
    private final Database database;

    private final Map<UUID, PlayerRecord> cache = new HashMap<>();
    private final Map<UUID, MatchStats> current = new HashMap<>();
    private final List<UUID> deathOrder = new ArrayList<>();

    private boolean matchActive = false;
    private long matchStartedMillis;
    private String matchModifies = "";

    public StatsManager(GreatUHCMain plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    // ---------------------------------------------------------------- ratings

    public PlayerRecord record(UUID uuid) {
        return cache.computeIfAbsent(uuid, id -> {
            PlayerRecord created = new PlayerRecord(id, id.toString());
            created.rating = plugin.getConfig().getDouble("rating_settings.default_rating", 1500.0);
            created.ratingRd = plugin.getConfig().getDouble("rating_settings.default_rd", 350.0);
            return created;
        });
    }

    public double getRating(UUID uuid) {
        return record(uuid).rating;
    }

    public void setRating(UUID uuid, double rating) {
        record(uuid).rating = rating;
    }

    public double getRD(UUID uuid) {
        return record(uuid).ratingRd;
    }

    public void setRD(UUID uuid, double rd) {
        record(uuid).ratingRd = rd;
    }

    public double getPeakRating(UUID uuid) {
        return record(uuid).peakRating;
    }

    public void setPeakRating(UUID uuid, double peak) {
        record(uuid).peakRating = peak;
    }

    public long getLastRDDecayMillis(UUID uuid) {
        long value = record(uuid).lastRdDecay;
        return value == 0 ? System.currentTimeMillis() : value;
    }

    public void setLastRDDecay(UUID uuid, long millis) {
        record(uuid).lastRdDecay = millis;
    }

    public boolean isCacheEmpty() {
        return cache.isEmpty();
    }

    public Collection<UUID> knownPlayers() {
        return cache.keySet();
    }

    // ------------------------------------------------------------ match hooks

    public void beginMatch(int matchId, Collection<UUID> participants, Collection<String> modifies) {
        current.clear();
        deathOrder.clear();
        matchStartedMillis = System.currentTimeMillis();
        matchModifies = String.join(",", modifies);
        matchActive = true;
        for (UUID uuid : participants) {
            MatchStats stats = new MatchStats(uuid);
            current.put(uuid, stats);
        }
    }

    public boolean isMatchActive() {
        return matchActive;
    }

    public MatchStats matchStats(UUID uuid) {
        return current.get(uuid);
    }

    public void recordKill(UUID killer) {
        MatchStats stats = current.get(killer);
        if (stats != null) {
            stats.kills++;
        }
    }

    public void recordDeath(UUID victim) {
        MatchStats stats = current.get(victim);
        if (stats != null) {
            stats.deaths++;
            deathOrder.add(victim);
        }
    }

    public void addDamageDealt(UUID attacker, double amount) {
        MatchStats stats = current.get(attacker);
        if (stats != null) {
            stats.damageDealt += amount;
        }
    }

    public void addDamageTaken(UUID victim, double amount) {
        MatchStats stats = current.get(victim);
        if (stats != null) {
            stats.damageTaken += amount;
        }
    }

    public void recordGoldenHead(UUID player) {
        MatchStats stats = current.get(player);
        if (stats != null) {
            record(player).goldenHeadsEaten++;
        }
    }

    public void recordCraft(UUID player, boolean extraUltimate) {
        MatchStats stats = current.get(player);
        if (stats == null) {
            return;
        }
        PlayerRecord record = record(player);
        if (extraUltimate) {
            record.extraUltimatesCrafted++;
        } else {
            record.ultimatesCrafted++;
        }
    }

    public void recordMobKill(UUID player) {
        MatchStats stats = current.get(player);
        if (stats != null) {
            record(player).mobsKilled++;
        }
    }

    public void recordOre(UUID player) {
        MatchStats stats = current.get(player);
        if (stats != null) {
            record(player).oresMined++;
        }
    }

    public void tickPlayTime(Collection<UUID> participants) {
        for (UUID uuid : participants) {
            MatchStats stats = current.get(uuid);
            if (stats != null) {
                stats.playTicks++;
            }
        }
    }

    /**
     * Applies the match to the cache and writes it in a single transaction.
     *
     * <p>A team win records every member as a winner. {@code winner_uuid} keeps the first one so a reader
     * that only knows that column still sees a winner.
     *
     * @param winners       winners, empty if the match ended without one
     * @param ratingDeltas  rating change per participant, empty when the match is not rated
     */
    public void endMatch(List<UUID> winners, Map<UUID, Double> ratingDeltas) {
        if (!matchActive) {
            return;
        }
        List<UUID> winnerList = winners == null ? List.of() : List.copyOf(winners);
        matchActive = false;
        Map<UUID, MatchStats> results = new HashMap<>(current);
        int participants = results.size();
        for (int i = 0; i < deathOrder.size(); i++) {
            MatchStats stats = results.get(deathOrder.get(i));
            if (stats != null) {
                stats.placement = participants - i;
            }
        }
        List<PlayerRecord> snapshot = new ArrayList<>();
        for (MatchStats stats : results.values()) {
            if (stats.placement == 0) {
                stats.placement = 1;
            }
            stats.won = winnerList.contains(stats.uuid);
            stats.ratingDelta = ratingDeltas.getOrDefault(stats.uuid, 0.0);
            if (plugin.gameManager != null) {
                stats.kit = plugin.gameManager.getPreGameManager().getPlayerKit(stats.uuid).name();
            }
            PlayerRecord record = record(stats.uuid);
            stats.ratingBefore = record.rating - stats.ratingDelta;
            record.games++;
            record.wins += stats.won ? 1 : 0;
            record.kills += stats.kills;
            record.deaths += stats.deaths;
            record.damageDealt += stats.damageDealt;
            record.damageTaken += stats.damageTaken;
            record.playTicks += stats.playTicks;
            record.name = safeName(stats.uuid);
            // The storage thread must not read records that a later match keeps mutating.
            snapshot.add(copyOf(record));
        }

        long started = matchStartedMillis;
        int durationTicks = plugin.gameManager == null ? 0 : plugin.gameManager.getMatchElapsedTicks();
        String modifies = matchModifies;
        Map<UUID, MatchStats> resultsSnapshot = results;
        database.run(() -> writeMatch(started, durationTicks, modifies, winnerList, resultsSnapshot, snapshot));
        current.clear();
        deathOrder.clear();
    }

    private void writeMatch(long started, int durationTicks, String modifies, List<UUID> winners,
                            Map<UUID, MatchStats> results, List<PlayerRecord> snapshot) {
        try (Connection connection = database.connection()) {
            connection.setAutoCommit(false);
            String insertMatch = """
                    INSERT INTO uhc_match (started, ended, players, winner_uuid, winner_uuids, modifies, duration_ticks)
                    VALUES (?, ?, ?, ?, ?, ?, ?)""";
            long matchId = -1L;
            if (database.getDialect() == Database.Dialect.POSTGRESQL) {
                // PostgreSQL only returns the key through RETURNING.
                try (PreparedStatement insert = connection.prepareStatement(insertMatch + " RETURNING id")) {
                    bindMatch(insert, started, results.size(), winners, modifies, durationTicks);
                    try (ResultSet keys = insert.executeQuery()) {
                        if (keys.next()) {
                            matchId = keys.getLong(1);
                        }
                    }
                }
            } else {
                try (PreparedStatement insert = connection.prepareStatement(insertMatch, Statement.RETURN_GENERATED_KEYS)) {
                    bindMatch(insert, started, results.size(), winners, modifies, durationTicks);
                    insert.executeUpdate();
                    try (ResultSet keys = insert.getGeneratedKeys()) {
                        if (keys.next()) {
                            matchId = keys.getLong(1);
                        }
                    }
                }
            }
            if (matchId < 0) {
                connection.rollback();
                plugin.console(Level.SEVERE, plugin.i18n.trText("console.match_id_failed"));
                return;
            }
            try (PreparedStatement insert = connection.prepareStatement("""
                    INSERT INTO uhc_match_player
                        (match_id, uuid, kit, kills, damage_dealt, damage_taken, placement, rating_delta, rating_before)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""")) {
                for (MatchStats stats : results.values()) {
                    insert.setLong(1, matchId);
                    insert.setString(2, stats.uuid.toString());
                    insert.setString(3, stats.kit);
                    insert.setInt(4, stats.kills);
                    insert.setDouble(5, stats.damageDealt);
                    insert.setDouble(6, stats.damageTaken);
                    insert.setInt(7, stats.placement);
                    insert.setDouble(8, stats.ratingDelta);
                    insert.setDouble(9, stats.ratingBefore);
                    insert.addBatch();
                }
                insert.executeBatch();
            }
            try (PreparedStatement insert = playerUpsert(connection)) {
                for (PlayerRecord record : snapshot) {
                    bindPlayer(insert, record);
                    insert.addBatch();
                }
                insert.executeBatch();
            }
            connection.commit();
        } catch (SQLException e) {
            String consoleMessage = plugin.i18n.trText("console.store_results_failed");
            plugin.console(Level.SEVERE, consoleMessage);
            plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
        }
    }

    private void bindMatch(PreparedStatement insert, long started, int players, List<UUID> winners,
                           String modifies, int durationTicks) throws SQLException {
        insert.setLong(1, started);
        insert.setLong(2, System.currentTimeMillis());
        insert.setInt(3, players);
        insert.setString(4, winners.isEmpty() ? null : winners.get(0).toString());
        insert.setString(5, winners.isEmpty() ? null : joinUuids(winners));
        insert.setString(6, modifies);
        insert.setInt(7, durationTicks);
    }

    private static String joinUuids(List<UUID> uuids) {
        StringBuilder out = new StringBuilder();
        for (UUID uuid : uuids) {
            if (!out.isEmpty()) {
                out.append(',');
            }
            out.append(uuid);
        }
        return out.toString();
    }

    /** True when {@code self} is among the winners of a match, reading both the old and the new column. */
    private static boolean isWinner(ResultSet rows, String self) throws SQLException {
        String single = rows.getString("winner_uuid");
        if (self.equals(single)) {
            return true;
        }
        String many = rows.getString("winner_uuids");
        if (many == null) {
            return false;
        }
        for (String uuid : many.split(",")) {
            if (self.equals(uuid)) {
                return true;
            }
        }
        return false;
    }

    /** Writes every cached player row again. Called on shutdown and by the periodic save. */
    public void flush() {
        if (cache.isEmpty()) {
            return;
        }
        // Copy the fields on the calling (main) thread; the storage thread must never read live records.
        List<PlayerRecord> snapshot = new ArrayList<>(cache.size());
        for (PlayerRecord record : cache.values()) {
            snapshot.add(copyOf(record));
        }
        database.run(() -> {
            try (Connection connection = database.connection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement insert = playerUpsert(connection)) {
                    for (PlayerRecord record : snapshot) {
                        bindPlayer(insert, record);
                        insert.addBatch();
                    }
                    insert.executeBatch();
                }
                connection.commit();
            } catch (SQLException e) {
                String consoleMessage = plugin.i18n.trText("console.flush_stats_failed");
                plugin.console(Level.SEVERE, consoleMessage);
                plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
            }
        });
    }

    // ------------------------------------------------------------------- load

    /** Blocking initial load. Runs once during startup, before any tick needs a rating. */
    public void loadAll() {
        Map<UUID, String> names = new HashMap<>();
        try (Connection connection = database.connection();
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT uuid, name FROM uhc_player")) {
            while (rows.next()) {
                try {
                    names.put(UUID.fromString(rows.getString("uuid")), rows.getString("name"));
                } catch (IllegalArgumentException ignored) {
                    // skip malformed rows
                }
            }
        } catch (SQLException e) {
            String consoleMessage = plugin.i18n.trText("console.load_names_failed");
            plugin.console(Level.SEVERE, consoleMessage);
            plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
        }
        try (Connection connection = database.connection();
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT * FROM uhc_stats")) {
            while (rows.next()) {
                try {
                    PlayerRecord record = new PlayerRecord(UUID.fromString(rows.getString("uuid")), null);
                    record.name = names.getOrDefault(record.uuid, record.uuid.toString());
                    record.games = rows.getInt("games");
                    record.wins = rows.getInt("wins");
                    record.kills = rows.getInt("kills");
                    record.deaths = rows.getInt("deaths");
                    record.damageDealt = rows.getDouble("damage_dealt");
                    record.damageTaken = rows.getDouble("damage_taken");
                    record.goldenHeadsEaten = rows.getInt("golden_heads_eaten");
                    record.ultimatesCrafted = rows.getInt("ultimates_crafted");
                    record.extraUltimatesCrafted = rows.getInt("extra_ultimates_crafted");
                    record.mobsKilled = rows.getInt("mobs_killed");
                    record.oresMined = rows.getInt("ores_mined");
                    record.rating = rows.getDouble("rating");
                    record.ratingRd = rows.getDouble("rating_rd");
                    record.peakRating = rows.getDouble("peak_rating");
                    record.lastRdDecay = rows.getLong("last_rd_decay");
                    record.playTicks = rows.getLong("play_ticks");
                    cache.put(record.uuid, record);
                } catch (IllegalArgumentException ignored) {
                    // skip malformed rows
                }
            }
        } catch (SQLException e) {
            String consoleMessage = plugin.i18n.trText("console.load_stats_failed");
            plugin.console(Level.SEVERE, consoleMessage);
            plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
        }
        plugin.console(Level.INFO, plugin.i18n.trText("console.players_loaded", cache.size()));
    }

    /** Copies ratings from the pre-1.4 {@code ratings.yml}. Returns the number of imported players. */
    public int importLegacy(org.bukkit.configuration.file.YamlConfiguration legacy) {
        if (!cache.isEmpty()) {
            return 0;
        }
        var section = legacy.getConfigurationSection("ratings");
        if (section == null) {
            return 0;
        }
        int imported = 0;
        for (String rawUuid : section.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(rawUuid);
            } catch (IllegalArgumentException e) {
                continue;
            }
            PlayerRecord record = record(uuid);
            record.name = safeName(uuid);
            record.rating = section.getDouble(rawUuid + ".rating", record.rating);
            record.ratingRd = section.getDouble(rawUuid + ".rd", record.ratingRd);
            record.peakRating = section.getDouble(rawUuid + ".peak_rating", 0.0);
            record.lastRdDecay = section.getLong(rawUuid + ".last_rd_decay", 0L);
            imported++;
        }
        flush();
        return imported;
    }

    // -------------------------------------------------------------------- top

    /** Leaderboard entry. */
    public record TopEntry(String name, double value) {
    }

    private static final Map<String, String> TOP_COLUMNS = Map.of(
            "kills", "kills",
            "wins", "wins",
            "rating", "rating",
            "games", "games",
            "deaths", "deaths",
            "damage_dealt", "damage_dealt",
            "mobs_killed", "mobs_killed",
            "ores_mined", "ores_mined");

    public static String topColumn(String stat) {
        return TOP_COLUMNS.get(stat);
    }

    public void top(String stat, int limit, Consumer<List<TopEntry>> callback) {
        String column = TOP_COLUMNS.getOrDefault(stat, "wins");
        database.run(() -> {
            List<TopEntry> entries = new ArrayList<>();
            String sql = """
                    SELECT COALESCE(p.name, s.uuid) AS name, s.%s AS value
                    FROM uhc_stats s LEFT JOIN uhc_player p ON p.uuid = s.uuid
                    ORDER BY s.%s DESC LIMIT %d""".formatted(column, column, Math.max(1, Math.min(limit, 100)));
            try (Connection connection = database.connection();
                 Statement statement = connection.createStatement();
                 ResultSet rows = statement.executeQuery(sql)) {
                while (rows.next()) {
                    entries.add(new TopEntry(rows.getString("name"), rows.getDouble("value")));
                }
            } catch (SQLException e) {
                String consoleMessage = plugin.i18n.trText("console.leaderboard_failed");
                plugin.console(Level.SEVERE, consoleMessage);
                plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
            }
            List<TopEntry> result = entries;
            if (!plugin.isEnabled()) {
                return;
            }
            if (!plugin.isEnabled()) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (plugin.isEnabled()) {
                    callback.accept(result);
                }
            });
        });
    }

    // -------------------------------------------------------------- match history

    /** One finished match of a player, reconstructed from {@code uhc_match_player}. */
    public record HistoryRow(long matchId, boolean won, double ratingBefore, double ratingDelta, int placement,
                             List<OpponentRow> opponents) {
    }

    public record OpponentRow(String name, double rating) {
    }

    public void history(UUID uuid, int limit, Consumer<List<HistoryRow>> callback) {
        int rows = Math.max(1, Math.min(limit, 100));
        database.run(() -> {
            Map<Long, List<OpponentRow>> opponents = new java.util.LinkedHashMap<>();
            Map<Long, HistoryRow> entries = new java.util.LinkedHashMap<>();
            String sql = """
                    SELECT recent.id AS match_id, recent.winner_uuid, recent.winner_uuids,
                           me.rating_delta, me.rating_before, me.placement,
                           COALESCE(p.name, op.uuid) AS opp_name, op.rating_before AS opp_rating
                    FROM (SELECT m.id, m.winner_uuid, m.winner_uuids
                          FROM uhc_match_player mp JOIN uhc_match m ON m.id = mp.match_id
                          WHERE mp.uuid = ? ORDER BY m.id DESC LIMIT %d) recent
                    JOIN uhc_match_player me ON me.match_id = recent.id AND me.uuid = ?
                    LEFT JOIN uhc_match_player op ON op.match_id = recent.id AND op.uuid <> ?
                    LEFT JOIN uhc_player p ON p.uuid = op.uuid
                    ORDER BY recent.id DESC""".formatted(rows);
            try (Connection connection = database.connection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                String self = uuid.toString();
                statement.setString(1, self);
                statement.setString(2, self);
                statement.setString(3, self);
                try (ResultSet resultRows = statement.executeQuery()) {
                    while (resultRows.next()) {
                        long matchId = resultRows.getLong("match_id");
                        if (!entries.containsKey(matchId)) {
                            entries.put(matchId, new HistoryRow(matchId,
                                    isWinner(resultRows, self),
                                    resultRows.getDouble("rating_before"),
                                    resultRows.getDouble("rating_delta"),
                                    resultRows.getInt("placement"),
                                    new ArrayList<>()));
                            opponents.put(matchId, new ArrayList<>());
                        }
                        String opponentName = resultRows.getString("opp_name");
                        if (opponentName != null) {
                            opponents.get(matchId).add(new OpponentRow(opponentName, resultRows.getDouble("opp_rating")));
                        }
                    }
                }
            } catch (SQLException e) {
                String consoleMessage = plugin.i18n.trText("console.history_failed");
                plugin.console(Level.SEVERE, consoleMessage);
                plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
            }
            List<HistoryRow> result = new ArrayList<>();
            for (HistoryRow entry : entries.values()) {
                result.add(new HistoryRow(entry.matchId(), entry.won(), entry.ratingBefore(), entry.ratingDelta(),
                        entry.placement(), opponents.getOrDefault(entry.matchId(), List.of())));
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (plugin.isEnabled()) {
                    callback.accept(result);
                }
            });
        });
    }

    // ------------------------------------------------------------------ helpers

    private static PlayerRecord copyOf(PlayerRecord source) {
        PlayerRecord copy = new PlayerRecord(source.uuid, source.name);
        copy.games = source.games;
        copy.wins = source.wins;
        copy.kills = source.kills;
        copy.deaths = source.deaths;
        copy.damageDealt = source.damageDealt;
        copy.damageTaken = source.damageTaken;
        copy.goldenHeadsEaten = source.goldenHeadsEaten;
        copy.ultimatesCrafted = source.ultimatesCrafted;
        copy.extraUltimatesCrafted = source.extraUltimatesCrafted;
        copy.mobsKilled = source.mobsKilled;
        copy.oresMined = source.oresMined;
        copy.rating = source.rating;
        copy.ratingRd = source.ratingRd;
        copy.peakRating = source.peakRating;
        copy.lastRdDecay = source.lastRdDecay;
        copy.playTicks = source.playTicks;
        return copy;
    }

    private String safeName(UUID uuid) {
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name == null ? uuid.toString() : name;
    }

    private PreparedStatement playerUpsert(Connection connection) throws SQLException {
        String columns = "(uuid, games, wins, kills, deaths, damage_dealt, damage_taken, golden_heads_eaten, "
                + "ultimates_crafted, extra_ultimates_crafted, mobs_killed, ores_mined, rating, rating_rd, "
                + "peak_rating, last_rd_decay, play_ticks)";
        String placeholders = "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        if (database.getDialect() == Database.Dialect.MYSQL) {
            String update = """
                    games=VALUES(games), wins=VALUES(wins), kills=VALUES(kills), deaths=VALUES(deaths),
                    damage_dealt=VALUES(damage_dealt), damage_taken=VALUES(damage_taken),
                    golden_heads_eaten=VALUES(golden_heads_eaten), ultimates_crafted=VALUES(ultimates_crafted),
                    extra_ultimates_crafted=VALUES(extra_ultimates_crafted), mobs_killed=VALUES(mobs_killed),
                    ores_mined=VALUES(ores_mined), rating=VALUES(rating), rating_rd=VALUES(rating_rd),
                    peak_rating=VALUES(peak_rating), last_rd_decay=VALUES(last_rd_decay),
                    play_ticks=VALUES(play_ticks)""";
            return connection.prepareStatement("INSERT INTO uhc_stats " + columns + " VALUES " + placeholders
                    + " ON DUPLICATE KEY UPDATE " + update);
        }
        String update = """
                games=EXCLUDED.games, wins=EXCLUDED.wins, kills=EXCLUDED.kills, deaths=EXCLUDED.deaths,
                damage_dealt=EXCLUDED.damage_dealt, damage_taken=EXCLUDED.damage_taken,
                golden_heads_eaten=EXCLUDED.golden_heads_eaten, ultimates_crafted=EXCLUDED.ultimates_crafted,
                extra_ultimates_crafted=EXCLUDED.extra_ultimates_crafted, mobs_killed=EXCLUDED.mobs_killed,
                ores_mined=EXCLUDED.ores_mined, rating=EXCLUDED.rating, rating_rd=EXCLUDED.rating_rd,
                peak_rating=EXCLUDED.peak_rating, last_rd_decay=EXCLUDED.last_rd_decay,
                play_ticks=EXCLUDED.play_ticks""";
        return connection.prepareStatement("INSERT INTO uhc_stats " + columns + " VALUES " + placeholders
                + " ON CONFLICT(uuid) DO UPDATE SET " + update);
    }

    private void bindPlayer(PreparedStatement insert, PlayerRecord record) throws SQLException {
        insert.setString(1, record.uuid.toString());
        insert.setInt(2, record.games);
        insert.setInt(3, record.wins);
        insert.setInt(4, record.kills);
        insert.setInt(5, record.deaths);
        insert.setDouble(6, record.damageDealt);
        insert.setDouble(7, record.damageTaken);
        insert.setInt(8, record.goldenHeadsEaten);
        insert.setInt(9, record.ultimatesCrafted);
        insert.setInt(10, record.extraUltimatesCrafted);
        insert.setInt(11, record.mobsKilled);
        insert.setInt(12, record.oresMined);
        insert.setDouble(13, record.rating);
        insert.setDouble(14, record.ratingRd);
        insert.setDouble(15, record.peakRating);
        insert.setLong(16, record.lastRdDecay);
        insert.setLong(17, record.playTicks);
    }

    /** Player names are shown by the leaderboard, so they need their own table row. */
    public void upsertName(UUID uuid, String name) {
        database.run(() -> {
            try (Connection connection = database.connection();
                 PreparedStatement statement = connection.prepareStatement(database.getDialect() == Database.Dialect.MYSQL
                         ? "INSERT INTO uhc_player (uuid, name, first_seen, last_seen) VALUES (?, ?, ?, ?) "
                         + "ON DUPLICATE KEY UPDATE name=VALUES(name), last_seen=VALUES(last_seen)"
                         : "INSERT INTO uhc_player (uuid, name, first_seen, last_seen) VALUES (?, ?, ?, ?) "
                         + "ON CONFLICT(uuid) DO UPDATE SET name=EXCLUDED.name, last_seen=EXCLUDED.last_seen")) {
                long now = System.currentTimeMillis();
                statement.setString(1, uuid.toString());
                statement.setString(2, name);
                statement.setLong(3, now);
                statement.setLong(4, now);
                statement.executeUpdate();
            } catch (SQLException e) {
                String consoleMessage = plugin.i18n.trText("console.store_name_failed");
                plugin.console(Level.SEVERE, consoleMessage);
                plugin.getLogger().log(Level.SEVERE, consoleMessage, e);
            }
        });
    }
}
