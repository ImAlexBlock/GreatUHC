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

import io.github.greatericontop.greatuhc.game.GamePhase;
import io.github.greatericontop.greatuhc.modify.Modify;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class GreatUHCCommand implements CommandExecutor, TabCompleter {

    private final GreatUHCMain plugin;
    public GreatUHCCommand(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private Component toggleLine(String nameKey, boolean state, String command) {
        String stateText = plugin.i18n.trPlain(state ? "command.on" : "command.off");
        return plugin.i18n.tr("command.toggle", plugin.i18n.trPlain(nameKey), stateText)
                .clickEvent(ClickEvent.runCommand(String.format("/greatuhc %s", command)))
                .hoverEvent(plugin.i18n.tr("command.toggle_hover"));
    }

    private Component button(String key, ClickEvent event) {
        return plugin.i18n.tr(key).clickEvent(event);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(plugin.i18n.tr("command.panel_header"));
            sender.sendMessage(plugin.i18n.tr("command.panel_state",
                    plugin.gameManager.getCurrentPhase().name(),
                    String.valueOf(plugin.gameManager.getAliveCount()),
                    String.valueOf(plugin.gameManager.getQueueManager().queueSize())));
            sender.sendMessage(plugin.i18n.tr("command.panel_modifies",
                    plugin.gameManager.getActiveModifies().isEmpty()
                            ? plugin.i18n.trPlain("command.none")
                            : plugin.modifyManager.describe(plugin.gameManager.getActiveModifies())));
            sender.sendMessage(Component.empty());
            sender.sendMessage(toggleLine("command.name.double_heads", plugin.uhcDoubleHeads, "double-heads"));
            sender.sendMessage(toggleLine("command.name.powerful_heads", plugin.uhcPowerfulHeads, "powerful-heads"));
            sender.sendMessage(toggleLine("command.name.mining_modifier", plugin.uhcMiningModifier, "mining-modifier"));
            sender.sendMessage(toggleLine("command.name.starting_heads", plugin.uhcStartingHeads, "starting-heads"));
            sender.sendMessage(toggleLine("command.name.random_ultimate", plugin.uhcRandomUltimate, "random-ultimate"));
            sender.sendMessage(Component.empty());
            sender.sendMessage(toggleLine("command.name.fast_reflexes", plugin.uhcFastReflexes, "fast-reflexes"));
            sender.sendMessage(toggleLine("command.name.enhanced_kits", plugin.uhcEnhancedKits, "enhanced-kits"));
            sender.sendMessage(toggleLine("command.name.debug_mode", plugin.debugMode, "debug-mode"));
            sender.sendMessage(Component.empty());
            sender.sendMessage(button("command.button.crafts", ClickEvent.runCommand("/greatuhc crafts")));
            sender.sendMessage(button("command.button.reload", ClickEvent.runCommand("/greatuhc reload")));
            sender.sendMessage(button("command.button.extend_clock", ClickEvent.suggestCommand("/greatuhc extend-clock ")));
            sender.sendMessage(button("command.button.queue_time", ClickEvent.suggestCommand("/greatuhc queue-time ")));
            sender.sendMessage(button("command.button.stop", ClickEvent.runCommand("/greatuhc stop")));
            sender.sendMessage(plugin.i18n.tr("command.panel_footer"));
            return true;
        }
        switch (args[0]) {
            case "crafts" -> {
                plugin.craftLimiter.clearCrafts();
                sender.sendMessage(plugin.i18n.tr("command.crafts_cleared"));
                return true;
            }
            case "reload" -> {
                plugin.doReload();
                sender.sendMessage(plugin.i18n.tr("command.reloaded"));
                return true;
            }
            case "stop" -> {
                if (!plugin.gameManager.getCurrentPhase().isRunning()) {
                    sender.sendMessage(plugin.i18n.tr("uhc.not_running"));
                    return true;
                }
                plugin.gameManager.stop();
                Bukkit.broadcast(plugin.i18n.tr("uhc.stopped"));
                return true;
            }
            case "extend-clock" -> {
                int seconds = 30;
                if (args.length > 1) {
                    try {
                        seconds = Integer.parseInt(args[1]);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(plugin.i18n.tr("generic.invalid_number"));
                        return true;
                    }
                }
                plugin.gameManager.extend(seconds);
                Bukkit.broadcast(plugin.i18n.tr("uhc.clock_extended", String.valueOf(seconds)));
                return true;
            }
            case "queue-time" -> {
                int seconds;
                if (args.length < 2) {
                    sender.sendMessage(plugin.i18n.tr("usage.queue_time"));
                    return true;
                }
                try {
                    seconds = Integer.parseInt(args[1]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(plugin.i18n.tr("generic.invalid_number"));
                    return true;
                }
                if (plugin.gameManager.getCurrentPhase() != GamePhase.COUNTDOWN) {
                    sender.sendMessage(plugin.i18n.tr("uhc.no_countdown"));
                    return true;
                }
                plugin.gameManager.setCountdownSeconds(seconds);
                sender.sendMessage(plugin.i18n.tr("uhc.queue_time_set", String.valueOf(seconds)));
                return true;
            }
            case "double-heads" -> {
                plugin.uhcDoubleHeads = !plugin.uhcDoubleHeads;
                return toggleReport(sender, "Double Heads", plugin.uhcDoubleHeads);
            }
            case "powerful-heads" -> {
                plugin.uhcPowerfulHeads = !plugin.uhcPowerfulHeads;
                return toggleReport(sender, "Powerful Heads", plugin.uhcPowerfulHeads);
            }
            case "mining-modifier" -> {
                plugin.uhcMiningModifier = !plugin.uhcMiningModifier;
                return toggleReport(sender, "Mining Modifier", plugin.uhcMiningModifier);
            }
            case "starting-heads" -> {
                plugin.uhcStartingHeads = !plugin.uhcStartingHeads;
                return toggleReport(sender, "Starting Heads", plugin.uhcStartingHeads);
            }
            case "random-ultimate" -> {
                plugin.uhcRandomUltimate = !plugin.uhcRandomUltimate;
                return toggleReport(sender, "Random Ultimate", plugin.uhcRandomUltimate);
            }
            case "fast-reflexes" -> {
                plugin.uhcFastReflexes = !plugin.uhcFastReflexes;
                return toggleReport(sender, "Fast Reflexes", plugin.uhcFastReflexes);
            }
            case "enhanced-kits" -> {
                plugin.uhcEnhancedKits = !plugin.uhcEnhancedKits;
                return toggleReport(sender, "Enhanced Kits", plugin.uhcEnhancedKits);
            }
            case "debug-mode" -> {
                plugin.debugMode = !plugin.debugMode;
                return toggleReport(sender, "Debug Mode", plugin.debugMode);
            }
            case "modifies" -> {
                if (args.length < 2) {
                    sender.sendMessage(plugin.i18n.tr("usage.modifies"));
                    return true;
                }
                Modify modify = Modify.byId(args[1]);
                if (modify == null) {
                    sender.sendMessage(plugin.i18n.tr("command.unknown_modify",
                            args[1]));
                    return true;
                }
                sender.sendMessage(plugin.i18n.tr("command.modify_state",
                        plugin.i18n.trPlain(modify.translationKey()),
                        plugin.gameManager.isActive(modify)
                                ? plugin.i18n.trPlain("command.on") : plugin.i18n.trPlain("command.off")));
                return true;
            }
            case "change-rating" -> {
                if (args.length < 4) {
                    sender.sendMessage(plugin.i18n.tr("usage.change_rating"));
                    return true;
                }
                OfflinePlayer player = Bukkit.getOfflinePlayer(args[1]);
                double rating;
                double rd;
                try {
                    rating = Double.parseDouble(args[2]);
                    rd = Double.parseDouble(args[3]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(plugin.i18n.tr("generic.invalid_number"));
                    return true;
                }
                plugin.ratingManager.setRating(player.getUniqueId(), rating);
                plugin.ratingManager.setRD(player.getUniqueId(), rd);
                sender.sendMessage(plugin.i18n.tr("command.rating_changed",
                        String.valueOf(player.getName()),
                        String.format("%.0f", rating),
                        String.format("%.0f", rd)));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private boolean toggleReport(CommandSender sender, String name, boolean state) {
        sender.sendMessage(plugin.i18n.tr("command.toggled",
                name,
                state ? plugin.i18n.trPlain("command.on") : plugin.i18n.trPlain("command.off")));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> mainCommands = Arrays.asList(
                    "crafts", "reload", "extend-clock", "queue-time", "stop", "modifies",

                    "double-heads", "powerful-heads", "mining-modifier", "starting-heads", "random-ultimate",

                    "fast-reflexes", "enhanced-kits", "debug-mode", "change-rating"
            );
            return StringUtil.copyPartialMatches(args[0], mainCommands, new ArrayList<>(mainCommands.size()));
        }
        if (args.length == 2 && args[0].equals("extend-clock")) {
            return List.of("<seconds>");
        }
        if (args.length == 2 && args[0].equals("queue-time")) {
            return List.of("<seconds>");
        }
        if (args.length == 2 && args[0].equals("modifies")) {
            List<String> ids = new ArrayList<>();
            for (Modify modify : Modify.values()) {
                ids.add(modify.id());
            }
            return StringUtil.copyPartialMatches(args[1], ids, new ArrayList<>(ids.size()));
        }
        if (args.length >= 2 && args[0].equals("change-rating")) {
            if (args.length == 2) {
                List<String> playerNames = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    playerNames.add(player.getName());
                }
                return StringUtil.copyPartialMatches(args[1], playerNames, new ArrayList<>(playerNames.size()));
            }
            if (args.length == 3) {
                return List.of("<rating>");
            }
            if (args.length == 4) {
                return List.of("<rd>");
            }
        }
        return null;
    }

}
