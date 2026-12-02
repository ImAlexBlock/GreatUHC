package io.github.greatericontop.greatuhc.game;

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
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

/**
 * Join, quit and reconnect rules: only participants (and bypass holders) may join a running match, and a quitting
 * participant leaves a body behind.
 */
public class ConnectionListener implements Listener {

    private final GreatUHCMain plugin;

    public ConnectionListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    @EventHandler()
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        if (!phase.isRunning()) {
            return;
        }
        UUID uuid = event.getUniqueId();
        if (plugin.gameManager.isParticipant(uuid)) {
            return;
        }
        // Operators may join at any time; the permission is checked again after the login completes.
        if (Bukkit.getOfflinePlayer(uuid).isOp()) {
            return;
        }
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, plugin.i18n.tr("join.in_progress"));
    }

    @EventHandler()
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.statsManager.upsertName(player.getUniqueId(), player.getName());
        GamePhase phase = plugin.gameManager.getCurrentPhase();

        if (phase == GamePhase.WAITING || phase == GamePhase.COUNTDOWN) {
            plugin.gameManager.getLobbyManager().sendToLobby(player);
            plugin.gameManager.getQueueManager().onPlayerCountChanged(true);
            return;
        }
        if (!phase.isRunning()) {
            return;
        }
        if (plugin.gameManager.isParticipant(player.getUniqueId())) {
            plugin.gameManager.handleRejoin(player);
            return;
        }
        if (!player.hasPermission("greatuhc.bypass")) {
            player.kick(plugin.i18n.tr("join.in_progress"));
            return;
        }
        player.setGameMode(GameMode.SPECTATOR);
        World world = plugin.gameManager.getOverworld();
        if (world != null) {
            player.teleport(world.getSpawnLocation());
        }
        plugin.gameManager.getLobbyManager().giveReturnItem(player);
        player.sendMessage(plugin.i18n.tr("join.spectator"));
    }

    @EventHandler()
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        plugin.gameManager.getOfflineBodies().onQuit(player);
        if (phase == GamePhase.WAITING || phase == GamePhase.COUNTDOWN) {
            plugin.gameManager.getQueueManager().onPlayerCountChanged(false);
        } else if (phase.isRunning()) {
            plugin.gameManager.checkWinnerNow();
        }
    }
}
