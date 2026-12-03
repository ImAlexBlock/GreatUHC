package io.github.greatericontop.greatuhc.scoreboard;

/*
 * Copyright (C) 2023-present greateric.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import io.github.greatericontop.greatuhc.GreatUHCMain;
import io.github.greatericontop.greatuhc.game.GameManager;
import io.github.greatericontop.greatuhc.game.GamePhase;
import io.github.greatericontop.greatuhc.i18n.I18n;
import io.github.greatericontop.greatuhc.rating.RatingManager;
import io.github.greatericontop.greatuhc.storage.MatchStats;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Built-in compact sidebar. Each player owns a private scoreboard, so personal rows can differ per player.
 *
 * <p>Every row is one line: {@code label » value}. The right column stays blank, which keeps the sidebar as
 * wide as its longest row instead of pushing values to the screen edge. Text is set through
 * {@link Score#customName(Component)}, a Paper feature that renders a component instead of the entry string.
 *
 * <p>Box-drawing characters are never used: the default font draws {@code ─} and {@code │} one pixel wide
 * and adds letter spacing, so lines come out as separated stubs.
 */
public class SidebarService implements Listener {

    private static final String OBJECTIVE_ID = "uhc_sidebar";
    /** Every visible value changes at most once a second. */
    private static final long UPDATE_PERIOD_TICKS = 10L;
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private static final TextColor SEPARATOR = TextColor.color(0x4A5568);
    private static final TextColor VALUE = TextColor.color(0xF2F2F2);
    private static final TextColor SAFE = TextColor.color(0x8FE388);
    private static final TextColor WARN = TextColor.color(0xFFC857);
    private static final TextColor DANGER = TextColor.color(0xFF5F5F);
    private static final TextColor MUTED = TextColor.color(0x6B7280);

    private final GreatUHCMain plugin;
    private final Map<UUID, Board> boards = new HashMap<>();
    private boolean enabled;

    public SidebarService(GreatUHCMain plugin) {
        this.plugin = plugin;
        this.enabled = plugin.getConfig().getBoolean("scoreboard.enabled", true);
    }

    public void start() {
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 20L, UPDATE_PERIOD_TICKS);
    }

    public void reloadFromConfig() {
        enabled = plugin.getConfig().getBoolean("scoreboard.enabled", true);
        if (!enabled) {
            clearAll();
        }
    }

    /** Restores the vanilla scoreboard for every online player. */
    public void clearAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
        boards.clear();
    }

    @EventHandler()
    public void onQuit(PlayerQuitEvent event) {
        boards.remove(event.getPlayer().getUniqueId());
    }

    private void tick() {
        if (!enabled) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            render(player);
        }
    }

    private void render(Player player) {
        String key = layoutKey(player);
        Board board = boards.get(player.getUniqueId());
        if (board == null || !board.key.equals(key)) {
            board = create(key);
            boards.put(player.getUniqueId(), board);
            player.setScoreboard(board.scoreboard);
        }
        for (Row row : board.rows) {
            Component line = row.line(player);
            if (!line.equals(row.last)) {
                row.last = line;
                row.score.customName(line);
            }
        }
    }

    // ------------------------------------------------------------------ layouts

    private String layoutKey(Player player) {
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        if (phase == GamePhase.ENDING) {
            return "ending";
        }
        if (!phase.isMatch()) {
            return "lobby";
        }
        if (player == null) {
            return "match";
        }
        boolean alive = plugin.gameManager.isParticipant(player.getUniqueId())
                && !plugin.gameManager.isEliminated(player.getUniqueId());
        return alive ? "match" : "spectator";
    }

    private Board create(String key) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = scoreboard.registerNewObjective(OBJECTIVE_ID, Criteria.DUMMY,
                plugin.i18n.tr("sidebar.title"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        objective.numberFormat(NumberFormat.blank());

        List<Spec> specs = specs(key);
        Board board = new Board(key, scoreboard);
        for (int i = 0; i < specs.size(); i++) {
            Spec spec = specs.get(i);
            Score score = objective.getScore("line" + i);
            score.setScore(specs.size() - i);
            score.numberFormat(NumberFormat.blank());
            if (spec.value == null) {
                score.customName(Component.space());
                continue;
            }
            Component label = plugin.i18n.tr(spec.labelKey);
            score.customName(line(label, spec.value.apply(null)));
            board.rows.add(new Row(score, label, spec.value));
        }
        return board;
    }

    private List<Spec> specs(String key) {
        List<Spec> specs = new ArrayList<>();
        switch (key) {
            case "lobby" -> {
                specs.add(new Spec("sidebar.label.online", player -> value(String.valueOf(Bukkit.getOnlinePlayers().size()))));
                specs.add(new Spec("sidebar.label.starts_in", player -> startsIn()));
                specs.add(Spec.blank());
                specs.add(new Spec("sidebar.label.rating", this::rating));
            }
            case "ending" -> {
                specs.add(new Spec("sidebar.label.winner", player -> winner()));
                specs.add(Spec.blank());
                specs.add(new Spec("sidebar.label.rating", this::rating));
            }
            case "spectator" -> {
                specs.add(new Spec("sidebar.label.phase", player -> phase()));
                specs.add(new Spec("sidebar.label.time", player -> time()));
                specs.add(new Spec("sidebar.label.alive", player -> alive()));
                specs.add(new Spec("sidebar.label.border", player -> border()));
            }
            default -> {
                specs.add(new Spec("sidebar.label.phase", player -> phase()));
                specs.add(new Spec("sidebar.label.time", player -> time()));
                specs.add(new Spec("sidebar.label.alive", player -> alive()));
                specs.add(new Spec("sidebar.label.border", player -> border()));
                specs.add(Spec.blank());
                specs.add(new Spec("sidebar.label.kills", this::kills));
                specs.add(new Spec("sidebar.label.rating", this::rating));
            }
        }
        return specs;
    }

    /** One row: grey label, {@code »}, coloured value. */
    private Component line(Component label, Component value) {
        return label.append(Component.text(" \u00BB ", SEPARATOR)).append(value);
    }

    // ------------------------------------------------------------------- values

    private Component value(String text) {
        return Component.text(text, VALUE);
    }

    private Component value(String text, TextColor color) {
        return Component.text(text, color);
    }

    private Component phase() {
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        return Component.text(plugin.i18n.trText(phase.translationKey()), colorOf(phase));
    }

    private static TextColor colorOf(GamePhase phase) {
        return switch (phase) {
            case GRACE_PERIOD -> SAFE;
            case PVP -> DANGER;
            case DEATHMATCH -> TextColor.color(0xC792EA);
            case ENDING -> WARN;
            default -> VALUE;
        };
    }

    private Component time() {
        int ticks = plugin.gameManager.getTicksLeft();
        if (ticks < 0) {
            return value(plugin.i18n.trText("sidebar.value.none"), MUTED);
        }
        return value(GameManager.formatTime((ticks + 19) / 20));
    }

    private Component startsIn() {
        GameManager gameManager = plugin.gameManager;
        if (gameManager.getCurrentPhase() != GamePhase.COUNTDOWN) {
            return value(plugin.i18n.trText("sidebar.value.waiting"), MUTED);
        }
        int ticks = Math.max(0, gameManager.getTicksLeft());
        return value(GameManager.formatTime((ticks + 19) / 20));
    }

    private Component border() {
        World world = plugin.gameManager.getOverworld();
        if (world == null) {
            return value(plugin.i18n.trText("sidebar.value.none"), MUTED);
        }
        int radius = (int) (world.getWorldBorder().getSize() / 2);
        TextColor color = radius <= 30 ? DANGER : radius <= 100 ? WARN : VALUE;
        return value("\u00B1" + radius, color);
    }

    private Component alive() {
        GameManager gameManager = plugin.gameManager;
        int alive = gameManager.getAliveCount();
        int total = gameManager.getParticipants().size();
        TextColor color = alive <= 5 ? DANGER : alive <= 15 ? WARN : VALUE;
        return value(alive + " / " + total, color);
    }

    private Component kills(Player player) {
        if (player == null) {
            return value(plugin.i18n.trText("sidebar.value.none"), MUTED);
        }
        MatchStats stats = plugin.statsManager.matchStats(player.getUniqueId());
        return value(String.valueOf(stats == null ? 0 : stats.kills));
    }

    private Component rating(Player player) {
        if (player == null) {
            return value(plugin.i18n.trText("sidebar.value.none"), MUTED);
        }
        return I18n.legacy(RatingManager.renderRating(plugin.ratingManager.getDisplayedRating(player.getUniqueId())));
    }

    private Component winner() {
        String winner = plugin.gameManager.getWinnerName();
        if (winner == null) {
            return value(plugin.i18n.trText("sidebar.value.none"), MUTED);
        }
        return value(winner, WARN);
    }

    // --------------------------------------------------------------------- dump

    /**
     * Renders a layout as legacy text lines for {@code /uhc debug sidebar}. A null key picks the layout the
     * player (or the server) is in now; a null player renders the personal rows as their empty state.
     */
    public List<String> dumpLines(String key, Player player) {
        String layout = (key == null) ? layoutKey(player) : key;
        List<String> lines = new ArrayList<>();
        lines.add(LEGACY.serialize(plugin.i18n.tr("sidebar.title")));
        for (Spec spec : specs(layout)) {
            if (spec.value == null) {
                lines.add("");
                continue;
            }
            lines.add(LEGACY.serialize(line(plugin.i18n.tr(spec.labelKey), spec.value.apply(player))));
        }
        return lines;
    }

    // -------------------------------------------------------------------- types

    private record Spec(String labelKey, Function<Player, Component> value) {
        private static Spec blank() {
            return new Spec(null, null);
        }
    }

    private static final class Row {
        private final Score score;
        private final Component label;
        private final Function<Player, Component> value;
        private Component last = null;

        private Row(Score score, Component label, Function<Player, Component> value) {
            this.score = score;
            this.label = label;
            this.value = value;
        }

        private Component line(Player player) {
            return label.append(Component.text(" \u00BB ", SEPARATOR)).append(value.apply(player));
        }
    }

    private static final class Board {
        private final String key;
        private final Scoreboard scoreboard;
        private final List<Row> rows = new ArrayList<>();

        private Board(String key, Scoreboard scoreboard) {
            this.key = key;
            this.scoreboard = scoreboard;
        }
    }
}
