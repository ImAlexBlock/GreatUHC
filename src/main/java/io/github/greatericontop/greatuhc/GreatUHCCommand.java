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
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class GreatUHCCommand implements CommandExecutor, TabCompleter {

    private final GreatUHCMain plugin;
    public GreatUHCCommand(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private Component toggleLine(String nameKey, boolean state, String command) {
        String stateText = plugin.i18n.trPlain(state ? "command.on" : "command.off");
        return plugin.i18n.tr("command.toggle", plugin.i18n.trPlain(nameKey), stateText)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(plugin.i18n.tr("command.toggle_hover"));
    }

    /** One runtime switch of {@code /uhc modify}. */
    private record Toggle(String id, String nameKey, BooleanSupplier get, Consumer<Boolean> set) {
    }

    private List<Toggle> toggles() {
        return List.of(
                new Toggle("double-heads", "command.name.double_heads",
                        () -> plugin.uhcDoubleHeads, value -> plugin.uhcDoubleHeads = value),
                new Toggle("powerful-heads", "command.name.powerful_heads",
                        () -> plugin.uhcPowerfulHeads, value -> plugin.uhcPowerfulHeads = value),
                new Toggle("mining-modifier", "command.name.mining_modifier",
                        () -> plugin.uhcMiningModifier, value -> plugin.uhcMiningModifier = value),
                new Toggle("starting-heads", "command.name.starting_heads",
                        () -> plugin.uhcStartingHeads, value -> plugin.uhcStartingHeads = value),
                new Toggle("random-ultimate", "command.name.random_ultimate",
                        () -> plugin.uhcRandomUltimate, value -> plugin.uhcRandomUltimate = value),
                new Toggle("fast-reflexes", "command.name.fast_reflexes",
                        () -> plugin.uhcFastReflexes, value -> plugin.uhcFastReflexes = value),
                new Toggle("enhanced-kits", "command.name.enhanced_kits",
                        () -> plugin.uhcEnhancedKits, value -> plugin.uhcEnhancedKits = value)
        );
    }

    private Toggle toggle(String id) {
        for (Toggle toggle : toggles()) {
            if (toggle.id().equals(id)) {
                return toggle;
            }
        }
        return null;
    }

    private static final List<String> GROUPS = List.of("start", "stop", "queue", "config", "modify", "debug");

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(plugin.i18n.tr("command.panel_header"));
        sender.sendMessage(plugin.i18n.tr("command.panel_state",
                plugin.i18n.trPlain(plugin.gameManager.getCurrentPhase().translationKey()),
                String.valueOf(plugin.gameManager.getAliveCount()),
                String.valueOf(plugin.gameManager.getQueueManager().queueSize())));
        sendActiveModifies(sender);
        sender.sendMessage(Component.empty());
        for (String group : GROUPS) {
            sender.sendMessage(plugin.i18n.tr("command.help.line", group, plugin.i18n.trPlain("command.help." + group)));
        }
        sender.sendMessage(plugin.i18n.tr("command.panel_footer"));
    }

    private void sendActiveModifies(CommandSender sender) {
        sender.sendMessage(plugin.i18n.tr("command.panel_modifies",
                plugin.gameManager.getActiveModifies().isEmpty()
                        ? plugin.i18n.trPlain("command.none")
                        : plugin.modifyManager.describe(plugin.gameManager.getActiveModifies())));
    }

    private void runStart(CommandSender sender) {
        if (plugin.gameManager.getCurrentPhase().isRunning()) {
            sender.sendMessage(plugin.i18n.tr("uhc.already_running"));
            return;
        }
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            sender.sendMessage(plugin.i18n.tr("uhc.no_players"));
            return;
        }
        plugin.gameManager.forceStart();
        sender.sendMessage(plugin.i18n.tr("uhc.starting"));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("uhcstart")) {
            runStart(sender);
            return true;
        }
        if (args.length == 0 || args[0].equals("help")) {
            sendHelp(sender);
            return true;
        }
        switch (args[0]) {
            case "start" -> {
                runStart(sender);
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
            case "queue" -> {
                return onQueue(sender, args);
            }
            case "config" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(plugin.i18n.tr("generic.players_only"));
                    return true;
                }
                plugin.configGui.open(player);
                return true;
            }
            case "modify" -> {
                return onModify(sender, args);
            }
            case "debug" -> {
                return onDebug(sender, args);
            }
            default -> {
                return false;
            }
        }
    }

    private boolean onQueue(CommandSender sender, String[] args) {
        if (args.length < 2 || !args[1].equals("time")) {
            sender.sendMessage(plugin.i18n.tr("command.queue_usage"));
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(plugin.i18n.tr("usage.queue_time"));
            return true;
        }
        int seconds;
        try {
            seconds = Integer.parseInt(args[2]);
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

    private boolean onModify(CommandSender sender, String[] args) {
        if (args.length == 1) {
            for (Toggle toggle : toggles()) {
                sender.sendMessage(toggleLine(toggle.nameKey(), toggle.get().getAsBoolean(),
                        "/greatuhc modify " + toggle.id()));
            }
            sender.sendMessage(plugin.i18n.tr("command.modify_list_hint"));
            return true;
        }
        if (args[1].equals("list")) {
            sendActiveModifies(sender);
            return true;
        }
        Toggle toggle = toggle(args[1]);
        if (toggle == null) {
            Modify modify = Modify.byId(args[1]);
            if (modify == null) {
                sender.sendMessage(plugin.i18n.tr("command.unknown_modify", args[1]));
                return true;
            }
            sender.sendMessage(plugin.i18n.tr("command.modify_state",
                    plugin.i18n.trPlain(modify.nameKey()),
                    plugin.gameManager.isActive(modify)
                            ? plugin.i18n.trPlain("command.on") : plugin.i18n.trPlain("command.off")));
            return true;
        }
        boolean value;
        if (args.length == 2) {
            value = !toggle.get().getAsBoolean();
        } else if (args[2].equalsIgnoreCase("on")) {
            value = true;
        } else if (args[2].equalsIgnoreCase("off")) {
            value = false;
        } else {
            sender.sendMessage(plugin.i18n.tr("command.modify_usage"));
            return true;
        }
        toggle.set().accept(value);
        return toggleReport(sender, plugin.i18n.trText(toggle.nameKey()), value);
    }

    private boolean onDebug(CommandSender sender, String[] args) {
        if (args.length == 1) {
            sender.sendMessage(plugin.i18n.tr("command.debug_usage"));
            return true;
        }
        switch (args[1]) {
            case "toggle" -> {
                plugin.debugMode = !plugin.debugMode;
                return toggleReport(sender, plugin.i18n.trText("command.name.debug_mode"), plugin.debugMode);
            }
            case "crafts" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(plugin.i18n.tr("generic.players_only"));
                    return true;
                }
                if (!plugin.debugCrafts.open(player)) {
                    sender.sendMessage(plugin.i18n.tr("command.debug_crafts_not_ready"));
                }
                return true;
            }
            case "clock" -> {
                if (args.length < 3) {
                    sender.sendMessage(plugin.i18n.tr("command.debug_clock_usage"));
                    return true;
                }
                int seconds;
                try {
                    seconds = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(plugin.i18n.tr("generic.invalid_number"));
                    return true;
                }
                plugin.gameManager.extend(seconds);
                Bukkit.broadcast(plugin.i18n.tr("uhc.clock_extended", String.valueOf(seconds)));
                return true;
            }
            case "rating" -> {
                if (args.length < 5) {
                    sender.sendMessage(plugin.i18n.tr("usage.change_rating"));
                    return true;
                }
                OfflinePlayer player = Bukkit.getOfflinePlayer(args[2]);
                double rating;
                double rd;
                try {
                    rating = Double.parseDouble(args[3]);
                    rd = Double.parseDouble(args[4]);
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
            case "bossbar" -> {
                sender.sendMessage(plugin.gameManager.bossBarTitle());
                return true;
            }
            case "sidebar" -> {
                String layout = args.length < 3 ? null : args[2];
                Player viewer = sender instanceof Player player ? player : null;
                for (String line : plugin.sidebar.dumpLines(layout, viewer)) {
                    sender.sendMessage(line);
                }
                return true;
            }
            case "phase" -> {
                if (args.length < 3) {
                    sender.sendMessage(plugin.i18n.tr("command.debug_usage"));
                    return true;
                }
                GamePhase phase = phaseByName(args[2]);
                if (phase == null) {
                    sender.sendMessage(plugin.i18n.tr("command.debug_phase_unknown", args[2], phaseNames()));
                    return true;
                }
                switch (phase) {
                    case WAITING -> plugin.gameManager.returnToLobby();
                    case COUNTDOWN -> plugin.gameManager.enterCountdown(
                            plugin.getConfig().getInt("queue.base_wait_seconds", 600));
                    case ENDING -> plugin.gameManager.enterEnding(null);
                    default -> {
                        if (!plugin.gameManager.getCurrentPhase().isRunning()) {
                            sender.sendMessage(plugin.i18n.tr("command.debug_no_match"));
                            return true;
                        }
                        plugin.gameManager.debugEnterPhase(phase);
                    }
                }
                sender.sendMessage(plugin.i18n.tr("command.debug_phase_set",
                        plugin.i18n.trPlain(phase.translationKey())));
                return true;
            }
            default -> {
                sender.sendMessage(plugin.i18n.tr("command.debug_usage"));
                return true;
            }
        }
    }

    private static GamePhase phaseByName(String name) {
        for (GamePhase phase : GamePhase.values()) {
            if (phase.name().equalsIgnoreCase(name)) {
                return phase;
            }
        }
        return null;
    }

    private static String phaseNames() {
        StringBuilder names = new StringBuilder();
        for (GamePhase phase : GamePhase.values()) {
            if (!names.isEmpty()) {
                names.append(", ");
            }
            names.append(phase.name().toLowerCase());
        }
        return names.toString();
    }

    private boolean toggleReport(CommandSender sender, String name, boolean state) {
        sender.sendMessage(plugin.i18n.tr("command.toggled",
                name,
                state ? plugin.i18n.trPlain("command.on") : plugin.i18n.trPlain("command.off")));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equals("uhcstart")) {
            return List.of();
        }
        if (args.length == 1) {
            List<String> mainCommands = new ArrayList<>(GROUPS);
            mainCommands.add("help");
            return StringUtil.copyPartialMatches(args[0], mainCommands, new ArrayList<>(mainCommands.size()));
        }
        String group = args[0];
        if (args.length == 2) {
            List<String> options = new ArrayList<>();
            switch (group) {
                case "queue" -> options.add("time");
                case "modify" -> {
                    for (Toggle toggle : toggles()) {
                        options.add(toggle.id());
                    }
                    options.add("list");
                    for (Modify modify : Modify.values()) {
                        options.add(modify.id());
                    }
                }
                case "debug" -> options.addAll(List.of("toggle", "phase", "crafts", "clock", "rating", "sidebar", "bossbar"));
                default -> {
                    return List.of();
                }
            }
            return StringUtil.copyPartialMatches(args[1], options, new ArrayList<>(options.size()));
        }
        if (args.length == 3 && group.equals("modify")) {
            return StringUtil.copyPartialMatches(args[2], List.of("on", "off"), new ArrayList<>(2));
        }
        if (group.equals("debug")) {
            if (args.length == 3 && args[1].equals("phase")) {
                List<String> phases = new ArrayList<>();
                for (GamePhase phase : GamePhase.values()) {
                    phases.add(phase.name().toLowerCase());
                }
                return StringUtil.copyPartialMatches(args[2], phases, new ArrayList<>(phases.size()));
            }
            if (args[1].equals("rating")) {
                if (args.length == 3) {
                    List<String> playerNames = new ArrayList<>();
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        playerNames.add(player.getName());
                    }
                    return StringUtil.copyPartialMatches(args[2], playerNames, new ArrayList<>(playerNames.size()));
                }
                if (args.length == 4) {
                    return List.of("<rating>");
                }
                if (args.length == 5) {
                    return List.of("<rd>");
                }
            }
        }
        return List.of();
    }

}
