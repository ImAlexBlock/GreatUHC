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
import io.github.greatericontop.greatuhc.team.TeamManager;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
 * Built-in Hypixel-style sidebar: centered title, left-aligned rows, blank section gaps, grey headings and
 * coloured values. Each player owns a private scoreboard, so personal rows can differ per player.
 *
 * <p>Text uses {@link Score#customName(Component)} with a blank number format. The Minecraft client centers
 * the objective title; row text stays left-aligned like Hypixel's sidebar.
 */
public class SidebarService implements Listener {

    private static final String OBJECTIVE_ID = "uhc_sidebar";
    /** Every visible value changes at most once a second. */
    private static final long UPDATE_PERIOD_TICKS = 10L;
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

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
            board = create(key, player);
            boards.put(player.getUniqueId(), board);
            player.setScoreboard(board.scoreboard);
        }
        // Teammate name tags and outlines are per viewer, so every board carries its own colours.
        if (plugin.teamManager != null && board.teamVersion != plugin.teamManager.version()) {
            board.teamVersion = plugin.teamManager.version();
            plugin.teamManager.applyColors(player, board.scoreboard);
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

    private Board create(String key, Player viewer) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        Component title = plugin.i18n.tr("sidebar.title");
        Objective objective = scoreboard.registerNewObjective(OBJECTIVE_ID, Criteria.DUMMY, title);
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        objective.numberFormat(NumberFormat.blank());

        List<Spec> specs = specs(key, viewer);
        Board board = new Board(key, scoreboard);
        for (int i = 0; i < specs.size(); i++) {
            Spec spec = specs.get(i);
            Score score = objective.getScore("line" + i);
            score.setScore(specs.size() - i);
            score.numberFormat(NumberFormat.blank());
            score.customName(line(spec, viewer));
            if (spec.value != null) {
                board.rows.add(new Row(score, spec));
            }
        }
        return board;
    }

    private List<Spec> specs(String key, Player viewer) {
        List<Spec> specs = new ArrayList<>();
        specs.add(Spec.blank());
        switch (key) {
            case "lobby" -> {
                specs.add(new Spec(null, player -> plugin.i18n.tr("sidebar.section.online")
                        .decoration(TextDecoration.BOLD, true)));
                specs.add(new Spec(null, player -> value(Bukkit.getOnlinePlayers().size() + " / "
                        + plugin.gameManager.getQueueManager().maxPlayers())));
                specs.add(Spec.blank());
                specs.add(new Spec(null, player -> plugin.i18n.tr("sidebar.section.starts_in")
                        .decoration(TextDecoration.BOLD, true)));
                specs.add(new Spec(null, player -> startsIn()));
                specs.add(Spec.blank());
                specs.add(new Spec(null, player -> plugin.i18n.tr("sidebar.section.rating")
                        .decoration(TextDecoration.BOLD, true)));
                specs.add(new Spec(null, this::rating));
            }
            case "ending" -> {
                specs.add(new Spec(null, player -> plugin.i18n.tr("sidebar.section.winner")
                        .decoration(TextDecoration.BOLD, true)));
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
                addTeamRows(specs, viewer);
            }
        }
        specs.add(Spec.blank());
        specs.add(new Spec(null, player -> Component.text(
                plugin.getConfig().getString("scoreboard.footer", "何意味"), WARN)
                .decoration(TextDecoration.BOLD, true)));
        return specs;
    }

    /** One row per teammate, fixed at board creation; the row renders empty if the team shrinks. */
    private void addTeamRows(List<Spec> specs, Player viewer) {
        if (viewer == null || plugin.teamManager == null || !plugin.teamManager.isTeamMatch()) {
            return;
        }
        List<UUID> teammates = plugin.teamManager.teammates(viewer.getUniqueId());
        if (teammates.isEmpty()) {
            return;
        }
        specs.add(Spec.blank());
        specs.add(new Spec(null, player -> plugin.i18n.tr("sidebar.section.team")
                .decoration(TextDecoration.BOLD, true)));
        for (int i = 0; i < teammates.size(); i++) {
            Spec row = new Spec(null, player -> Component.space());
            row.index = i;
            specs.add(row);
        }
    }

    private Component teammateRow(Player viewer, int index) {
        if (viewer == null) {
            return plugin.i18n.tr("sidebar.value.none");
        }
        List<UUID> teammates = plugin.teamManager.teammates(viewer.getUniqueId());
        if (index >= teammates.size()) {
            return Component.space();
        }
        UUID uuid = teammates.get(index);
        boolean dead = plugin.gameManager.isEliminated(uuid);
        Component name = Component.text(TeamManager.nameOf(uuid), dead ? TextColor.color(0x777777) : SAFE);
        return dead ? name.append(plugin.i18n.tr("sidebar.value.dead")) : name;
    }

    /** A blank row, a value-only row, or {@code label: value}. */
    private Component line(Spec spec, Player player) {
        if (spec.value == null) {
            return Component.space();
        }
        Component value = spec.index >= 0
                ? teammateRow(player, spec.index)
                : spec.value.apply(player);
        if (spec.labelKey == null) {
            return value;
        }
        Component label = plugin.i18n.tr(spec.labelKey).append(Component.text(": ", SEPARATOR));
        return label.append(value);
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
        return Component.text(GameManager.formatTime((ticks + 19) / 20), SAFE)
                .decoration(TextDecoration.BOLD, true);
    }

    private Component border() {
        GameManager gameManager = plugin.gameManager;
        if (!gameManager.getCurrentPhase().isRunning()) {
            return plugin.i18n.tr("sidebar.value.none");
        }
        World world = gameManager.getOverworld();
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
        lines.add(LEGACY.serialize(plugin.i18n.tr("sidebar.title")));
        for (Spec spec : specs(layout, player)) {
            lines.add(LEGACY.serialize(line(spec, player)));
        }
        return lines;
    }

    // -------------------------------------------------------------------- types

    private static final class Spec {
        private final String labelKey;
        private final Function<Player, Component> value;
        /** Set only for the team rows, which render one teammate each. */
        private int index = -1;

        private Spec(String labelKey, Function<Player, Component> value) {
            this.labelKey = labelKey;
            this.value = value;
        }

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
        private int teamVersion = -1;

        private Board(String key, Scoreboard scoreboard) {
            this.key = key;
            this.scoreboard = scoreboard;
        }
    }
}
