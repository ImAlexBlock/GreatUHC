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

    /** Logins between pre-login and join still occupy a queue slot; entries expire so a cancel cannot leak one. */
    private static final long RESERVATION_MILLIS = 15_000L;

    private final GreatUHCMain plugin;
    private final java.util.Map<UUID, Long> reservations = new java.util.concurrent.ConcurrentHashMap<>();

    public ConnectionListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private int queueOccupancy() {
        long cutoff = System.currentTimeMillis() - RESERVATION_MILLIS;
        reservations.entrySet().removeIf(entry -> entry.getValue() < cutoff);
        return Bukkit.getOnlinePlayers().size() + reservations.size();
    }

    @EventHandler()
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        UUID uuid = event.getUniqueId();
        if (phase == GamePhase.WAITING || phase == GamePhase.COUNTDOWN) {
            int max = plugin.gameManager.getQueueManager().maxPlayers();
            if (queueOccupancy() >= max && !Bukkit.getOfflinePlayer(uuid).isOp()) {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                        plugin.i18n.tr("queue.full", max));
                return;
            }
            reservations.put(uuid, System.currentTimeMillis());
            return;
        }
        if (!phase.isRunning()) {
            return;
        }
        if (plugin.gameManager.isParticipantAsync(uuid)) {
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
        event.joinMessage(null); // the plugin announces phases itself
        Player player = event.getPlayer();
        reservations.remove(player.getUniqueId());
        plugin.statsManager.upsertName(player.getUniqueId(), player.getName());
        plugin.gameManager.showBossBar(player);
        if (plugin.teamManager != null) {
            plugin.teamManager.onJoin(player);
        }
        GamePhase phase = plugin.gameManager.getCurrentPhase();

        if (phase == GamePhase.WAITING || phase == GamePhase.COUNTDOWN) {
            plugin.gameManager.getLobbyManager().sendToLobby(player);
            plugin.gameManager.getQueueManager().onPlayerCountChanged(true);
            // Build the next match world while players wait, so the start does not create chunks.
            Bukkit.getScheduler().runTask(plugin, () -> plugin.gameManager.prepareNextMatchWorld());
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
        plugin.spectatorMenu.refresh(player);
        player.sendMessage(plugin.i18n.tr("join.spectator"));
    }

    @EventHandler()
    public void onQuit(PlayerQuitEvent event) {
        event.quitMessage(null);
        Player player = event.getPlayer();
        reservations.remove(player.getUniqueId());
        plugin.gameManager.removeBossBarViewer(player);
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        plugin.gameManager.getOfflineBodies().onQuit(player);
        if (plugin.teamManager != null) {
            plugin.teamManager.onQuit(player);
        }
        if (phase == GamePhase.WAITING || phase == GamePhase.COUNTDOWN) {
            plugin.gameManager.getQueueManager().onPlayerQuit(player);
        } else if (phase.isRunning()) {
            plugin.gameManager.checkWinnerNow();
        }
    }
}
