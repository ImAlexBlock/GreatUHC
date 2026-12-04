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
import io.github.greatericontop.greatuhc.util.ChatTimes;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;

/**
 * Automatic start. Players waiting in the lobby form the queue; the timer shrinks with every extra player.
 */
public class QueueManager {

    private final GreatUHCMain plugin;
    private final GameManager gameManager;

    public QueueManager(GreatUHCMain plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
    }

    public int queueSize() {
        return Bukkit.getOnlinePlayers().size();
    }

    public int minPlayers() {
        return plugin.getConfig().getInt("queue.min_players", 2);
    }

    public int maxPlayers() {
        return plugin.getConfig().getInt("queue.max_players", 100);
    }

    /** Called after a join in the lobby. Never touches a running match. */
    public void onPlayerCountChanged(boolean joined) {
        onPlayerCountChanged(joined, queueSize());
    }

    /**
     * Called from {@code PlayerQuitEvent}, where the leaver is still in {@link Bukkit#getOnlinePlayers()},
     * so the size is computed without them.
     */
    public void onPlayerQuit(Player player) {
        int size = 0;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.getUniqueId().equals(player.getUniqueId())) {
                size++;
            }
        }
        onPlayerCountChanged(false, size);
    }

    private void onPlayerCountChanged(boolean joined, int size) {
        GamePhase phase = gameManager.getCurrentPhase();
        if (phase != GamePhase.WAITING && phase != GamePhase.COUNTDOWN) {
            return;
        }
        if (size < minPlayers()) {
            if (phase == GamePhase.COUNTDOWN) {
                cancel();
            }
            return;
        }
        if (phase == GamePhase.WAITING) {
            begin();
            return;
        }
        if (!joined) {
            return;
        }
        // COUNTDOWN and another player joined
        int remaining = gameManager.getTicksLeft() / 20;
        int reduce = plugin.getConfig().getInt("queue.reduce_per_join_seconds", 60);
        int floor = plugin.getConfig().getInt("queue.min_wait_after_reduce_seconds", 60);
        if (size >= maxPlayers()) {
            remaining = Math.min(remaining, plugin.getConfig().getInt("queue.start_at_max_players_seconds", 10));
        } else if (remaining >= 120) {
            remaining = Math.max(floor, remaining - reduce);
        } else {
            remaining = Math.min(remaining, floor);
        }
        gameManager.setCountdownSeconds(Math.max(1, remaining));
        announce(remaining);
    }

    private void begin() {
        int seconds = plugin.getConfig().getInt("queue.base_wait_seconds", 600);
        gameManager.enterCountdown(seconds);
        Bukkit.broadcast(plugin.i18n.tr("queue.started",
                String.valueOf(queueSize()),
                String.valueOf(maxPlayers()),
                ChatTimes.format(seconds)));
        announce(seconds);
    }

    /** Cancels the countdown and returns to WAITING; no-op outside COUNTDOWN. */
    public void cancel() {
        if (gameManager.getCurrentPhase() == GamePhase.COUNTDOWN) {
            gameManager.cancelCountdown();
            Bukkit.broadcast(plugin.i18n.tr("queue.cancelled"));
        }
    }

    /** Resets the queue after a match ended. */
    public void reset() {
        if (gameManager.getCurrentPhase() == GamePhase.COUNTDOWN) {
            gameManager.cancelCountdown();
        }
        onPlayerCountChanged(true);
    }

    /** Announcement for the given remaining time (SECONDS). */
    public void announce(int seconds) {
        if (seconds <= 0) {
            return;
        }
        boolean chat = seconds <= 60
                ? (seconds == 60 || seconds == 30 || seconds == 20 || seconds == 15 || seconds <= 10)
                : (seconds == 600 || seconds == 300 || seconds == 180 || seconds == 120);
        boolean title = seconds <= 60 && (seconds == 60 || seconds == 30 || seconds == 20 || seconds == 15 || seconds <= 10);
        if (chat) {
            Bukkit.broadcast(plugin.i18n.tr("queue.countdown_chat",
                    ChatTimes.format(seconds),
                    String.valueOf(queueSize()),
                    String.valueOf(maxPlayers())));
        }
        if (title) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.showTitle(Title.title(
                        plugin.i18n.tr("queue.countdown_title", ChatTimes.format(seconds)),
                        plugin.i18n.tr("queue.countdown_subtitle"),
                        Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(500))));
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);
            }
        }
    }

}
