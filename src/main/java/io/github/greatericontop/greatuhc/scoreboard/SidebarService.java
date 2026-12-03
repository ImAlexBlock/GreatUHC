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
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
 * Built-in Hypixel-style sidebar: bold title, right-aligned lines, blank section gaps, grey labels and
 * coloured values. Each player owns a private scoreboard, so personal rows can differ per player.
 *
 * <p>Rows are right-aligned by prefixing spaces. The vanilla sidebar always starts an entry at the left, so
 * padding is the only way to mimic Hypixel's right edge. Width counts CJK characters as two cells.
 *
 * <p>Text is set through {@link Score#customName(Component)} with a blank number format, which keeps the
 * numeric column empty and the sidebar as wide as its longest padded row.
 *
 * <p>Box-drawing characters are never used: the default font draws {@code ─} and {@code │} one pixel wide
 * and adds letter spacing, so lines come out as separated stubs.
 */
public class SidebarService implements Listener {

    private static final String OBJECTIVE_ID = "uhc_sidebar";
    /** Every visible value changes at most once a second. */
    private static final long UPDATE_PERIOD_TICKS = 10L;
    /** Visible width of the sidebar in half-width cells. */
    private static final int LINE_WIDTH = 20;
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private static final TextColor SEPARATOR = TextColor.color(0x555555);
    private static final TextColor VALUE = TextColor.color(0x55FF55);
    private static final TextColor TIME = TextColor.color(0xFFFFFF);
    private static final TextColor SAFE = TextColor.color(0x55FF55);
    private static final TextColor WARN = TextColor.color(0xFFAA00);
    private static final TextColor DANGER = TextColor.color(0xFF5555);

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
            Component line = line(row.spec, player);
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
        Component title = centered(plugin.i18n.tr("sidebar.title"));
        Objective objective = scoreboard.registerNewObjective(OBJECTIVE_ID, Criteria.DUMMY, title);
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        objective.numberFormat(NumberFormat.blank());

        List<Spec> specs = specs(key);
        Board board = new Board(key, scoreboard);
        for (int i = 0; i < specs.size(); i++) {
            Spec spec = specs.get(i);
            Score score = objective.getScore("line" + i);
            score.setScore(specs.size() - i);
            score.numberFormat(NumberFormat.blank());
            score.customName(line(spec, null));
            if (spec.value != null) {
                board.rows.add(new Row(score, spec));
            }
        }
        return board;
    }

    private List<Spec> specs(String key) {
        List<Spec> specs = new ArrayList<>();
        specs.add(Spec.blank());
        switch (key) {
            case "lobby" -> {
                specs.add(new Spec("sidebar.label.online", player -> value(String.valueOf(Bukkit.getOnlinePlayers().size()))));
                specs.add(Spec.blank());
                specs.add(new Spec("sidebar.label.starts_in", player -> startsIn()));
                specs.add(new Spec("sidebar.label.rating", this::rating));
            }
            case "ending" -> {
                specs.add(new Spec(null, player -> winner()));
                specs.add(Spec.blank());
                specs.add(new Spec("sidebar.label.rating", this::rating));
            }
            case "spectator" -> {
                specs.add(new Spec(null, player -> phase()));
                specs.add(new Spec(null, player -> time()));
                specs.add(Spec.blank());
                specs.add(new Spec("sidebar.label.alive", player -> alive()));
                specs.add(new Spec("sidebar.label.border", player -> border()));
            }
            default -> {
                specs.add(new Spec(null, player -> phase()));
                specs.add(new Spec(null, player -> time()));
                specs.add(Spec.blank());
                specs.add(new Spec("sidebar.label.alive", player -> alive()));
                specs.add(new Spec("sidebar.label.border", player -> border()));
                specs.add(Spec.blank());
                specs.add(new Spec("sidebar.label.kills", this::kills));
                specs.add(new Spec("sidebar.label.rating", this::rating));
            }
        }
        return specs;
    }

    /** A blank row, a value-only header row, or {@code label: value}. */
    private Component line(Spec spec, Player player) {
        if (spec.value == null) {
            return Component.space();
        }
        Component value = spec.value.apply(player);
        if (spec.labelKey == null) {
            return right(value);
        }
        Component label = plugin.i18n.tr(spec.labelKey).append(Component.text(": ", SEPARATOR));
        return right(label.append(value));
    }

    // -------------------------------------------------------------- alignment

    private static Component right(Component text) {
        int pad = LINE_WIDTH - width(PLAIN.serialize(text));
        return pad <= 0 ? text : Component.text(" ".repeat(pad)).append(text);
    }

    private static Component centered(Component text) {
        int pad = Math.max(0, (LINE_WIDTH - width(PLAIN.serialize(text))) / 2);
        return pad == 0 ? text : Component.text(" ".repeat(pad)).append(text);
    }

    /** Display width in half-width cells; CJK and full-width forms count as two. */
    private static int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            width += isWide(codePoint) ? 2 : 1;
        }
        return width;
    }

    private static boolean isWide(int codePoint) {
        return codePoint >= 0x2E80 || (codePoint >= 0xFF01 && codePoint <= 0xFF60);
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
        return plugin.i18n.tr(phase.translationKey()).color(colorOf(phase))
                .decoration(TextDecoration.BOLD, true);
    }

    private static TextColor colorOf(GamePhase phase) {
        return switch (phase) {
            case GRACE_PERIOD -> SAFE;
            case PVP -> TextColor.color(0xFFFF55);
            case DEATHMATCH -> DANGER;
            case ENDING -> WARN;
            default -> VALUE;
        };
    }

    private Component time() {
        int ticks = plugin.gameManager.getTicksLeft();
        if (ticks < 0) {
            return plugin.i18n.tr("sidebar.value.none");
        }
        return Component.text(GameManager.formatTime((ticks + 19) / 20), TIME)
                .decoration(TextDecoration.BOLD, true);
    }

    private Component startsIn() {
        GameManager gameManager = plugin.gameManager;
        if (gameManager.getCurrentPhase() != GamePhase.COUNTDOWN) {
            return plugin.i18n.tr("sidebar.value.waiting");
        }
        int ticks = Math.max(0, gameManager.getTicksLeft());
        return Component.text(GameManager.formatTime((ticks + 19) / 20), TIME)
                .decoration(TextDecoration.BOLD, true);
    }

    private Component border() {
        World world = plugin.gameManager.getOverworld();
        if (world == null) {
            return plugin.i18n.tr("sidebar.value.none");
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
            return plugin.i18n.tr("sidebar.value.none");
        }
        MatchStats stats = plugin.statsManager.matchStats(player.getUniqueId());
        return value(String.valueOf(stats == null ? 0 : stats.kills));
    }

    private Component rating(Player player) {
        if (player == null) {
            return plugin.i18n.tr("sidebar.value.none");
        }
        return I18n.legacy(RatingManager.renderRating(plugin.ratingManager.getDisplayedRating(player.getUniqueId())));
    }

    private Component winner() {
        String winner = plugin.gameManager.getWinnerName();
        if (winner == null) {
            return plugin.i18n.tr("sidebar.value.none");
        }
        return Component.text(winner, WARN).decoration(TextDecoration.BOLD, true);
    }

    // --------------------------------------------------------------------- dump

    /**
     * Renders a layout as legacy text lines for {@code /uhc debug sidebar}. A null key picks the layout the
     * player (or the server) is in now; a null player renders the personal rows as their empty state.
     */
    public List<String> dumpLines(String key, Player player) {
        String layout = (key == null) ? layoutKey(player) : key;
        List<String> lines = new ArrayList<>();
        lines.add(LEGACY.serialize(centered(plugin.i18n.tr("sidebar.title"))));
        for (Spec spec : specs(layout)) {
            lines.add(LEGACY.serialize(line(spec, player)));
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
        private final Spec spec;
        private Component last = null;

        private Row(Score score, Spec spec) {
            this.score = score;
            this.spec = spec;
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
