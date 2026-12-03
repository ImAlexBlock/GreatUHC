package io.github.greatericontop.greatuhc.util;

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
import io.github.greatericontop.greatuhc.GreatUHCMain;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class GameUtils {

    /**
     * Spreads the players around (centerX, centerZ) inside the given world.
     *
     * <p>Same meaning as {@code /spreadplayers}: {@code minDistance} is the minimum distance between two players and
     * {@code maxRange} is the radius around the center. Implemented here because the command spreads inside the world
     * of its command source (the lobby), not inside the per-match world.
     */
    public static void spread(World world, int centerX, int centerZ, double minDistance, double maxRange,
                              List<Player> players) {
        Random random = new Random();
        List<Location> chosen = new ArrayList<>();
        double minSquared = minDistance * minDistance;
        // Bounded: a doable spacing succeeds in a few tries, an impossible one must not stall the tick.
        int attempts = 200;
        for (Player player : players) {
            Location best = null;
            for (int attempt = 0; attempt < attempts; attempt++) {
                double angle = random.nextDouble() * Math.PI * 2.0;
                double radius = Math.sqrt(random.nextDouble()) * maxRange;
                int x = (int) Math.round(centerX + radius * Math.cos(angle));
                int z = (int) Math.round(centerZ + radius * Math.sin(angle));
                Location spot = safeSpot(world, x, z);
                if (spot == null) {
                    continue;
                }
                best = spot;
                if (farEnough(spot, chosen, minSquared)) {
                    break;
                }
            }
            if (best != null) {
                chosen.add(best);
                player.teleport(best);
            }
        }
    }

    private static boolean farEnough(Location candidate, List<Location> chosen, double minSquared) {
        if (minSquared <= 0.0) {
            return true;
        }
        for (Location other : chosen) {
            double dx = other.getX() - candidate.getX();
            double dz = other.getZ() - candidate.getZ();
            if (dx * dx + dz * dz < minSquared) {
                return false;
            }
        }
        return true;
    }

    /** Highest spot with a solid floor and two empty blocks above; null when there is none nearby. */
    private static Location safeSpot(World world, int x, int z) {
        int top = world.getHighestBlockYAt(x, z);
        for (int y = top; y > top - 24 && y > world.getMinHeight(); y--) {
            if (!isFloor(world.getBlockAt(x, y, z))) {
                continue;
            }
            if (isEmpty(world.getBlockAt(x, y + 1, z)) && isEmpty(world.getBlockAt(x, y + 2, z))) {
                return new Location(world, x + 0.5, y + 1.0, z + 0.5);
            }
        }
        return null;
    }

    private static boolean isFloor(org.bukkit.block.Block block) {
        var type = block.getType();
        return !block.isLiquid() && !block.isPassable() && !type.name().endsWith("_LEAVES");
    }

    private static boolean isEmpty(org.bukkit.block.Block block) {
        return block.isEmpty() && !block.isLiquid();
    }

    public static void freezePlayers(GreatUHCMain plugin, int ticks) {
        Map<UUID, Location> locations = new HashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            locations.put(player.getUniqueId(), player.getLocation());
        }
        GamePhase boundGamePhase = plugin.gameManager.getCurrentPhase();
        new BukkitRunnable() {
            int counter = ticks / 5;
            public void run() {
                if (counter <= 0) {
                    cancel();
                    return;
                }
                if (plugin.gameManager.getCurrentPhase() != boundGamePhase) {
                    cancel();
                    return;
                }
                counter--;
                for (Player player : Bukkit.getOnlinePlayers()) {
                    Location previousLoc = locations.get(player.getUniqueId());
                    if (previousLoc == null) {
                        continue;
                    }
                    Location playerLoc = player.getLocation();
                    // only teleport when XYZ changes, allow changes to yaw/pitch
                    if (Math.abs(playerLoc.getX()-previousLoc.getX()) > 0.5
                            || Math.abs(playerLoc.getY() - previousLoc.getY()) > 1.25
                            || Math.abs(playerLoc.getZ() - previousLoc.getZ()) > 0.5) {
                        player.teleport(previousLoc);
                    }
                }
                if (counter == 0) {
                    Bukkit.broadcastMessage(plugin.i18n.trPlain("game.freeze_over"));
                } else if (counter % 4 == 0) {
                    int seconds = counter / 4;
                    Bukkit.broadcastMessage(plugin.i18n.trPlain("game.freeze_countdown", seconds));
                }
            }
        }.runTaskTimer(plugin, 5L, 5L);
    }

    public static int[] shuffleChest(Random random) {
        // Durstenfeld Shuffle
        int[] arr = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26};
        for (int i = arr.length-1; i >= 1; i--) {
            int other = random.nextInt(i+1); // 0 to i, inclusive
            int temp = arr[other];
            arr[other] = arr[i];
            arr[i] = temp;
        }
        return arr;
    }

    public static int[] shufflePositions(Random random) {
        // Durstenfeld Shuffle
        int[] arr = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31};
        for (int i = arr.length-1; i >= 1; i--) {
            int other = random.nextInt(i+1); // 0 to i, inclusive
            int temp = arr[other];
            arr[other] = arr[i];
            arr[i] = temp;
        }
        return arr;
    }

    public static Object[] shuffle(Random random, Object[] arr) {
        // Durstenfeld Shuffle
        for (int i = arr.length-1; i >= 1; i--) {
            int other = random.nextInt(i+1); // 0 to i, inclusive
            Object temp = arr[other];
            arr[other] = arr[i];
            arr[i] = temp;
        }
        return arr;
    }

}
