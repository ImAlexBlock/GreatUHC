package io.github.greatericontop.greatuhc.modify;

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
import io.github.greatericontop.greatuhc.game.GameManager;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.logging.Level;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Draws the modifies of a match and applies the effects that have no event to hook.
 */
public class ModifyManager {

    private static final String TEAM_NAME = "uhc_hidden";

    private final GreatUHCMain plugin;

    public ModifyManager(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    /** Applies {@code default_enabled} and, in random mode, every pool entry that passes its own roll. */
    public Set<Modify> draw() {
        Set<Modify> result = EnumSet.noneOf(Modify.class);
        for (String id : plugin.getConfig().getStringList("modifies.default_enabled")) {
            Modify modify = Modify.byId(id);
            if (modify == null) {
                plugin.console(Level.WARNING, plugin.i18n.trText("console.modify_unknown", id));
                continue;
            }
            result.add(modify);
        }
        if (!isRandomMode()) {
            return result;
        }
        for (Modify modify : randomPool()) {
            if (Math.random() < poolChance(modify)) {
                result.add(modify);
            }
        }
        return result;
    }

    /** Every enabled pool entry, in enum order. Also used as the rolling preview for the reveal. */
    public List<Modify> randomPool() {
        List<Modify> pool = new ArrayList<>();
        for (Modify modify : Modify.values()) {
            if (isPoolEnabled(modify)) {
                pool.add(modify);
            }
        }
        return pool;
    }

    public boolean isRandomMode() {
        return "random".equalsIgnoreCase(plugin.getConfig().getString("modifies.mode", "random"));
    }

    /** Forced by {@code default_enabled}; applied in both modes. */
    public boolean isForced(Modify modify) {
        return plugin.getConfig().getStringList("modifies.default_enabled").contains(modify.id());
    }

    public boolean isPoolEnabled(Modify modify) {
        return modify.kind() == Modify.Kind.RANDOM
                && plugin.getConfig().getBoolean("modifies.pool." + modify.id() + ".enabled", false);
    }

    /** Effective chance in [0, 1]; values outside the range are clamped so the menu matches the roll. */
    public double poolChance(Modify modify) {
        double chance = plugin.getConfig().getDouble("modifies.pool." + modify.id() + ".chance", 0.0);
        return Math.max(0.0, Math.min(1.0, chance));
    }

    /** Effects that need the whole match, applied once when the match starts. */
    public void applyMatchStart(GameManager gameManager) {
        if (gameManager.isActive(Modify.SILENCE_FIX)) {
            var overworld = gameManager.getOverworld();
            if (overworld != null) {
                overworld.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
                overworld.setTime(18000L);
            }
            Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
            Team team = scoreboard.getTeam(TEAM_NAME);
            if (team == null) {
                team = scoreboard.registerNewTeam(TEAM_NAME);
            }
            team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
            for (Player player : Bukkit.getOnlinePlayers()) {
                team.addEntry(player.getName());
            }
        }
    }

    /** Per-player effects, applied when the player spawns and on every reconnect. */
    public void applyPlayerStart(GameManager gameManager, Player player) {
        if (gameManager.isActive(Modify.ANCIENT_COMBAT)) {
            var attribute = player.getAttribute(Attribute.ATTACK_SPEED);
            if (attribute != null) {
                attribute.setBaseValue(40.0);
            }
        }
        if (gameManager.isActive(Modify.CRAZY_ENCHANT)) {
            player.setLevel(114514);
        }
        if (gameManager.isActive(Modify.SILENCE_FIX)) {
            Team team = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(TEAM_NAME);
            if (team == null) {
                team = Bukkit.getScoreboardManager().getMainScoreboard().registerNewTeam(TEAM_NAME);
                team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
            }
            team.addEntry(player.getName());
        }
    }

    /** Removes the modifies that changed player attributes. */
    public void clearPlayer(Player player) {
        var attribute = player.getAttribute(Attribute.ATTACK_SPEED);
        if (attribute != null) {
            attribute.setBaseValue(4.0);
        }
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = scoreboard.getTeam(TEAM_NAME);
        if (team != null) {
            team.removeEntry(player.getName());
        }
    }

    public void clearMatch() {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = scoreboard.getTeam(TEAM_NAME);
        if (team != null) {
            team.unregister();
        }
    }

    public String describe(Set<Modify> modifies) {
        List<String> names = new ArrayList<>();
        for (Modify modify : modifies) {
            names.add(plugin.i18n.trPlain(modify.nameKey()));
        }
        return String.join(plugin.i18n.trPlain("modify.separator"), names);
    }

    /** Seconds-to-tick helper for the golden leaves drop chance. */
    public double goldenLeavesChance() {
        return plugin.getConfig().getDouble("modifies.pool.golden_leaves.drop_chance", 0.005);
    }
}
