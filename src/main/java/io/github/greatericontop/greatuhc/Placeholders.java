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

import io.github.greatericontop.greatuhc.rating.RatingManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;

public class Placeholders extends PlaceholderExpansion {

    private final GreatUHCMain plugin;
    public Placeholders(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getAuthor() {
        return "greateric";
    }

    @Override
    public String getIdentifier() {
        return "GreatUHC";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public String onPlaceholderRequest(Player player, String args) {

        if (args.startsWith("border_")) {
            String worldName = args.substring(7);
            World world;
            if (worldName.equals("0") && player != null) {
                world = player.getWorld();
            } else {
                 world = plugin.getServer().getWorld(worldName);
            }
            if (world == null) {
                return plugin.i18n.trPlain("placeholder.world_missing", worldName);
            }
            WorldBorder border = world.getWorldBorder();
            int borderRadius = (int) (border.getSize() / 2);
            if (player != null) {
                int playerRadius = (int) Math.max(Math.abs(player.getLocation().getX()-border.getCenter().getX()), Math.abs(player.getLocation().getZ()-border.getCenter().getZ()));
                String color;
                if (borderRadius - playerRadius <= 30) {
                    color = "§c";
                } else if (borderRadius - playerRadius <= 60) {
                    color = "§6";
                } else if (borderRadius - playerRadius <= 100) {
                    color = "§e";
                } else {
                    color = "§a";
                }
                return String.format("%s-%d, +%d", color, borderRadius, borderRadius);
            } else {
                return plugin.i18n.trPlain("placeholder.border", borderRadius, borderRadius);
            }
        }

        if (args.equals("playersalive")) {
            return String.valueOf(getPlayersAliveCount());
        }

        if (args.equals("currentlyfighting")) {
            String info = plugin.fightingDisplay.getInformation(player);
            return (info == null) ? plugin.i18n.trPlain("placeholder.none") : info;
        }

        if (args.equals("timeleft1")) {
            return plugin.gameManager.getMessageLine1();
        }

        if (args.equals("timeleft2")) {
            return plugin.gameManager.getMessageLine2();
        }

        if (args.equals("myrating")) {
            if (player == null) {
                return plugin.i18n.trPlain("placeholder.not_available");
            }
            double displayedRating = plugin.ratingManager.getDisplayedRating(player.getUniqueId());
            return RatingManager.renderRating(displayedRating);
        }
        if (args.equals("myratingcolor")) {
            if (player == null) {
                return "";
            }
            double displayedRating = plugin.ratingManager.getDisplayedRating(player.getUniqueId());
            String color = RatingManager.getDisplayColor(displayedRating);
            return color;
        }
        if (args.equals("colorednamedisplay")) {
            if (player == null) {
                return "";
            }
            double displayedRating = plugin.ratingManager.getDisplayedRating(player.getUniqueId());
            return RatingManager.renderName(player.getName(), displayedRating);
        }

        return null;
    }

    /** Alive participants of the current match. Lobby players and spectators are not counted. */
    public int getPlayersAliveCount() {
        return plugin.gameManager.getAliveCount();
    }

}
