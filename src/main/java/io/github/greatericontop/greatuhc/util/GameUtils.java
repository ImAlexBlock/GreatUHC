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
import java.util.function.Consumer;

public class GameUtils {

    /** Candidate budget per player; it grows with the lobby so the minimum spacing stays reachable. */
    private static final int MIN_SPREAD_ATTEMPTS = 32;
    private static final int MAX_SPREAD_ATTEMPTS = 200;

    private static int attemptsFor(int players) {
        return Math.min(MAX_SPREAD_ATTEMPTS, Math.max(MIN_SPREAD_ATTEMPTS, players * 8));
    }

    /** Outcome of one spread; {@code cancelled} means the startup or world changed mid-flight. */
    public record SpreadResult(int fallbacks, int failures, boolean cancelled) {
    }

    /**
     * Spreads the players around (centerX, centerZ) inside the given world.
     *
     * <p>Same meaning as {@code /spreadplayers}: {@code minDistance} is the minimum distance between two players and
     * {@code maxRange} is the radius around the center. Implemented here because the command spreads inside the world
     * of its command source (the lobby), not inside the per-match world.
     *
     * @return how many players found no random spot and used the fallback near the center. Callers must
     *         not leave those players behind: the match world is the only valid place for them.
     */
    public static int spread(World world, int centerX, int centerZ, double minDistance, double maxRange,
                             List<Player> players) {
        Random random = new Random();
        List<Location> chosen = new ArrayList<>();
        double minSquared = minDistance * minDistance;
        int attempts = attemptsFor(players.size());
        int fallbacks = 0;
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
            if (best == null) {
                best = fallbackSpot(world, centerX, centerZ, false);
                fallbacks++;
            }
            chosen.add(best);
            player.teleport(best);
        }
        return fallbacks;
    }

    /**
     * Place the players like {@link #spread} but load every candidate chunk off the main thread first.
     *
     * <p>Chunk generation is the expensive part of a spread; doing it synchronously froze the tick for
     * tens of seconds. Each player requests one candidate at a time and stops at the first valid spot,
     * so a normal start only generates the chunks it actually uses. A placement only counts after the
     * destination chunk is loaded and the player is verifiably inside {@code world}.
     *
     * @param startupId token of the match start this spread belongs to; late callbacks no-op
     * @param done runs on the main thread once every player is placed or the spread is cancelled
     */
    public static void spreadAsync(GreatUHCMain plugin, World world, int centerX, int centerZ,
                                   double minDistance, double maxRange, List<Player> players,
                                   int startupId, Consumer<SpreadResult> done) {
        if (players.isEmpty()) {
            done.accept(new SpreadResult(0, 0, false));
            return;
        }
        List<UUID> ids = players.stream().map(Player::getUniqueId).toList();
        new AsyncSpread(plugin, world, centerX, centerZ, minDistance * minDistance, maxRange, ids, startupId, done)
                .start();
    }

    /** Main-thread state for one asynchronous spread. Chunk callbacks arrive on the main thread. */
    private static final class AsyncSpread {
        private final GreatUHCMain plugin;
        private final World world;
        private final int centerX;
        private final int centerZ;
        private final double minSquared;
        private final double maxRange;
        private final List<UUID> players;
        private final int startupId;
        private final Consumer<SpreadResult> done;
        private final Random random = new Random();
        private final List<Location> chosen = new ArrayList<>();
        private final int attempts;
        private int remaining;
        private int fallbacks;
        private int failures;
        private boolean finished;

        AsyncSpread(GreatUHCMain plugin, World world, int centerX, int centerZ, double minSquared,
                    double maxRange, List<UUID> players, int startupId, Consumer<SpreadResult> done) {
            this.plugin = plugin;
            this.world = world;
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.minSquared = minSquared;
            this.maxRange = maxRange;
            this.players = players;
            this.startupId = startupId;
            this.done = done;
            this.remaining = players.size();
            this.attempts = attemptsFor(players.size());
        }

        void start() {
            for (UUID id : players) {
                next(id, 0, null);
            }
        }

        private void next(UUID id, int attempt, Location best) {
            if (finished) {
                return;
            }
            if (!valid()) {
                abort();
                return;
            }
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isOnline()) {
                finishOne(false, false);
                return;
            }
            if (attempt >= attempts) {
                Location spot = best != null ? best : fallbackSpot(world, centerX, centerZ, true);
                chosen.add(spot);
                place(id, spot, best == null, 0);
                return;
            }
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = Math.sqrt(random.nextDouble()) * maxRange;
            int x = (int) Math.round(centerX + radius * Math.cos(angle));
            int z = (int) Math.round(centerZ + radius * Math.sin(angle));
            world.getChunkAtAsync(x >> 4, z >> 4, true, chunk -> {
                if (finished) {
                    return;
                }
                if (!valid()) {
                    abort();
                    return;
                }
                Location spot = chunk == null ? null : safeSpot(world, x, z);
                Location nextBest = best;
                if (spot != null) {
                    if (farEnough(spot, chosen, minSquared)) {
                        chosen.add(spot);
                        place(id, spot, false, 0);
                        return;
                    }
                    nextBest = spot;
                }
                next(id, attempt + 1, nextBest);
            });
        }

        /** Load the destination chunk, teleport on the main thread, and retry once with the fallback. */
        private void place(UUID id, Location spot, boolean fallback, int retry) {
            if (finished) {
                return;
            }
            if (!valid()) {
                abort();
                return;
            }
            world.getChunkAtAsync(spot.getBlockX() >> 4, spot.getBlockZ() >> 4, true, chunk -> {
                if (finished) {
                    return;
                }
                if (!valid()) {
                    abort();
                    return;
                }
                Player player = Bukkit.getPlayer(id);
                if (player == null || !player.isOnline()) {
                    finishOne(false, false);
                    return;
                }
                boolean placed = chunk != null && player.teleport(spot) && player.getWorld() == world;
                if (placed) {
                    plugin.gameManager.markPlaced(id);
                    finishOne(fallback, false);
                    return;
                }
                if (retry == 0) {
                    Location fallbackLocation = fallbackSpot(world, centerX, centerZ, true);
                    chosen.add(fallbackLocation);
                    place(id, fallbackLocation, true, 1);
                    return;
                }
                finishOne(fallback, true);
            });
        }

        private void finishOne(boolean fallback, boolean failure) {
            if (finished) {
                return;
            }
            if (failure) {
                failures++;
            } else if (fallback) {
                fallbacks++;
            }
            if (--remaining == 0) {
                complete();
            }
        }

        private void complete() {
            if (finished) {
                return;
            }
            finished = true;
            done.accept(new SpreadResult(fallbacks, failures, false));
        }

        private void abort() {
            if (finished) {
                return;
            }
            finished = true;
            done.accept(new SpreadResult(fallbacks, failures, true));
        }

        private boolean valid() {
            return plugin.isEnabled() && plugin.gameManager != null
                    && plugin.gameManager.isCurrentStartup(startupId)
                    && plugin.gameManager.getOverworld() == world;
        }
    }

    /**
     * Last resort for a player whose random samples all landed on water or on terrain with no floor.
     *
     * <p>Searches the generated chunks around the center, then returns the top of the center chunk as
     * an unconditional location, so the caller never leaves the player in the old world.
     *
     * @param loadedOnly skip chunks that are not loaded, for callers that must not generate anything
     */
    private static Location fallbackSpot(World world, int centerX, int centerZ, boolean loadedOnly) {
        for (int radius = 0; radius <= 32; radius += 8) {
            for (int dx = -radius; dx <= radius; dx += 8) {
                for (int dz = -radius; dz <= radius; dz += 8) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    int x = centerX + dx;
                    int z = centerZ + dz;
                    if (loadedOnly && !world.isChunkLoaded(x >> 4, z >> 4)) {
                        continue;
                    }
                    Location spot = safeSpot(world, x, z);
                    if (spot != null) {
                        return spot;
                    }
                }
            }
        }
        if (!loadedOnly || world.isChunkLoaded(centerX >> 4, centerZ >> 4)) {
            int top = world.getHighestBlockYAt(centerX, centerZ);
            return new Location(world, centerX + 0.5, top + 1.0, centerZ + 0.5);
        }
        return world.getSpawnLocation().clone();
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
            if (isFrozenParticipant(plugin, player)) {
                locations.put(player.getUniqueId(), player.getLocation());
            }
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
                    if (!isFrozenParticipant(plugin, player)) {
                        continue;
                    }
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

    /** Only living participants are frozen; spectators and bypass players move freely. */
    private static boolean isFrozenParticipant(GreatUHCMain plugin, Player player) {
        return plugin.gameManager.isParticipant(player.getUniqueId())
                && !plugin.gameManager.isEliminated(player.getUniqueId());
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
