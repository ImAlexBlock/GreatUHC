package io.github.greatericontop.greatuhc.team;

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
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** {@code /uhcteam <invite|accept|deny|leave|kick|list|menu> [player]} and {@code /tc <message>}. */
public final class TeamCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS =
            List.of("invite", "accept", "deny", "leave", "kick", "list", "menu");

    private final GreatUHCMain plugin;

    public TeamCommand(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private TeamManager teams() {
        return plugin.teamManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("uhcteamchat")) {
            return teamChat(sender, args);
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.i18n.tr("team.command.player_only"));
            return true;
        }
        if (args.length == 0) {
            player.sendMessage(plugin.i18n.tr("team.command.usage"));
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "menu" -> {
                if (!teams().isTeamMode()) {
                    player.sendMessage(plugin.i18n.tr("team.menu.disabled"));
                    return true;
                }
                plugin.teamMenu.open(player);
            }
            case "list" -> list(player);
            case "leave" -> teams().leave(player);
            case "invite" -> {
                if (args.length < 2) {
                    player.sendMessage(plugin.i18n.tr("team.command.usage"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    player.sendMessage(plugin.i18n.tr("team.command.unknown_player", args[1]));
                    return true;
                }
                teams().invite(player, target);
            }
            case "accept" -> {
                if (args.length < 2) {
                    player.sendMessage(plugin.i18n.tr("team.command.usage"));
                    return true;
                }
                Player inviter = Bukkit.getPlayerExact(args[1]);
                if (inviter == null) {
                    player.sendMessage(plugin.i18n.tr("team.command.unknown_player", args[1]));
                    return true;
                }
                teams().accept(player, inviter.getUniqueId());
            }
            case "deny" -> {
                if (args.length < 2) {
                    player.sendMessage(plugin.i18n.tr("team.command.usage"));
                    return true;
                }
                Player inviter = Bukkit.getPlayerExact(args[1]);
                if (inviter == null) {
                    player.sendMessage(plugin.i18n.tr("team.command.unknown_player", args[1]));
                    return true;
                }
                teams().deny(player, inviter.getUniqueId());
            }
            case "kick" -> {
                if (args.length < 2) {
                    player.sendMessage(plugin.i18n.tr("team.command.usage"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    player.sendMessage(plugin.i18n.tr("team.command.unknown_player", args[1]));
                    return true;
                }
                teams().kick(player, target.getUniqueId());
            }
            default -> player.sendMessage(plugin.i18n.tr("team.command.usage"));
        }
        return true;
    }

    private void list(Player player) {
        Team team = plugin.gameManager.getCurrentPhase().isRunning()
                ? teams().matchTeamOf(player.getUniqueId())
                : teams().lobbyTeamOf(player.getUniqueId());
        if (team == null) {
            player.sendMessage(plugin.i18n.tr("team.list.none"));
            return;
        }
        player.sendMessage(plugin.i18n.tr("team.list.header", team.size()));
        UUID leader = team.leader();
        for (UUID member : team.members) {
            var line = plugin.i18n.tr("team.list.entry", TeamManager.nameOf(member));
            if (member.equals(leader)) {
                line = line.append(plugin.i18n.tr("team.list.leader"));
            }
            player.sendMessage(line);
        }
    }

    private boolean teamChat(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.i18n.tr("team.command.player_only"));
            return true;
        }
        if (args.length == 0) {
            player.sendMessage(plugin.i18n.tr("team.chat.usage"));
            return true;
        }
        teams().chat(player, String.join(" ", args));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("uhcteamchat")) {
            return List.of();
        }
        if (args.length == 1) {
            List<String> result = new ArrayList<>();
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(args[0].toLowerCase())) {
                    result.add(sub);
                }
            }
            return result;
        }
        if (args.length == 2 && !args[0].equalsIgnoreCase("menu") && !args[0].equalsIgnoreCase("list")) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase().startsWith(args[1].toLowerCase())) {
                    names.add(player.getName());
                }
            }
            return names;
        }
        return List.of();
    }
}
