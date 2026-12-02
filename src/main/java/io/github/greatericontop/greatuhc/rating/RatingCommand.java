package io.github.greatericontop.greatuhc.rating;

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
import io.github.greatericontop.greatuhc.storage.StatsManager;
import io.github.greatericontop.greatuhc.util.GreatCommands;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class RatingCommand implements CommandExecutor, TabCompleter {

    private final GreatUHCMain plugin;
    public RatingCommand(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        OfflinePlayer target = GreatCommands.argumentOfflinePlayer(0, args);
        UUID uuid;
        String name;
        if (target == null) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(plugin.i18n.tr("generic.players_only"));
                return false;
            }
            uuid = player.getUniqueId();
            name = player.getName();
        } else {
            uuid = target.getUniqueId();
            name = target.getName() == null ? uuid.toString() : target.getName();
        }

        plugin.ratingManager.decayRD(uuid, true);
        double rating = plugin.ratingManager.getRating(uuid);
        double rd = plugin.ratingManager.getRD(uuid);
        double displayedRating = plugin.ratingManager.getDisplayedRating(uuid);
        double peakRating = plugin.ratingManager.getPeakRating(uuid);
        String title = RatingManager.getDisplayTitle(displayedRating);
        String displayName = title.isEmpty() ? name : title + " " + name;

        sender.sendMessage(plugin.i18n.tr("rating.header"));
        sender.sendMessage(plugin.i18n.trLegacy("rating.line",
                RatingManager.renderName(displayName, displayedRating),
                RatingManager.renderRating(displayedRating)));
        sender.sendMessage(plugin.i18n.tr("rating.performance",
                String.format("%.2f", rating),
                String.format("%.2f", rd)));
        sender.sendMessage(plugin.i18n.trLegacy("rating.peak",
                RatingManager.renderRating(peakRating)));
        plugin.statsManager.history(uuid, 10, rows -> {
            if (rows.isEmpty()) {
                return;
            }
            sender.sendMessage(plugin.i18n.tr("rating.recent_games"));
            for (StatsManager.HistoryRow row : rows) {
                StringBuilder opponents = new StringBuilder();
                for (int i = 0; i < row.opponents().size(); i++) {
                    StatsManager.OpponentRow opponent = row.opponents().get(i);
                    if (i > 0) {
                        opponents.append("§7, ");
                    }
                    opponents.append(RatingManager.renderName(opponent.name(), opponent.rating()));
                }
                String key = row.won() ? "rating.history_won" : "rating.history_lost";
                sender.sendMessage(plugin.i18n.trLegacy(key, opponents.toString(),
                        String.format("%s%.0f", row.ratingDelta() >= 0 ? "+" : "", row.ratingDelta())));
            }
            sender.sendMessage(plugin.i18n.tr("rating.footer"));
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> playerNames = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                playerNames.add(player.getName());
            }
            return StringUtil.copyPartialMatches(args[0], playerNames, new ArrayList<>(playerNames.size()));
        }
        return null;
    }

}
