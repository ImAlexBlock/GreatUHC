package io.github.greatericontop.greatuhc;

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

import io.github.greatericontop.greatuhc.storage.StatsManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;

/** /uhctop [kills|wins|rating|games]. */
public class UHCTopCommand implements CommandExecutor, TabCompleter {

    private static final List<String> STATS = List.of("kills", "wins", "rating", "games", "deaths",
            "damage_dealt", "mobs_killed", "ores_mined");

    private final GreatUHCMain plugin;

    public UHCTopCommand(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String stat = args.length > 0 ? args[0].toLowerCase() : "wins";
        if (StatsManager.topColumn(stat) == null) {
            sender.sendMessage(plugin.i18n.tr("top.unknown_stat", stat));
            return true;
        }
        sender.sendMessage(plugin.i18n.tr("top.header", plugin.i18n.trPlain("top.stat." + stat)));
        plugin.statsManager.top(stat, 10, entries -> {
            if (entries.isEmpty()) {
                sender.sendMessage(plugin.i18n.tr("top.empty"));
                return;
            }
            for (int i = 0; i < entries.size(); i++) {
                StatsManager.TopEntry entry = entries.get(i);
                String value = stat.equals("rating")
                        ? String.format("%.0f", entry.value())
                        : String.valueOf((long) entry.value());
                sender.sendMessage(plugin.i18n.tr("top.line",
                        String.valueOf(i + 1),
                        entry.name(),
                        value));
            }
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return StringUtil.copyPartialMatches(args[0], STATS, new ArrayList<>(STATS.size()));
        }
        return null;
    }
}
