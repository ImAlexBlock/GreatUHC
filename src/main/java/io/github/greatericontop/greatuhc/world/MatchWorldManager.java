package io.github.greatericontop.greatuhc.world;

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
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Owns the worlds of the current match. Every match gets a fresh overworld and nether, both deleted afterwards.
 */
public class MatchWorldManager {

    /** Prefix of every match world folder. */
    public static final String PREFIX = "uhc_match_";

    private final GreatUHCMain plugin;
    private final Random random = new Random();

    private World overworld;
    private World nether;
    /** Match id of the world created during the lobby wait, or -1 when none is prepared. */
    private int preparedMatchId = -1;

    public MatchWorldManager(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public World getOverworld() {
        return overworld;
    }

    public World getNether() {
        return nether;
    }

    public void create(int matchId) {
        preparedMatchId = -1;
        String overworldName = PREFIX + matchId;
        String netherName = overworldName + "_nether";

        overworld = Bukkit.createWorld(new WorldCreator(overworldName)
                .environment(World.Environment.NORMAL)
                .type(WorldType.NORMAL)
                .seed(random.nextLong())
                .generateStructures(false));
        nether = Bukkit.createWorld(new WorldCreator(netherName)
                .environment(World.Environment.NETHER)
                .type(WorldType.NORMAL)
                .seed(random.nextLong())
                .generateStructures(false));
        if (overworld == null || nether == null) {
            throw new IllegalStateException("Could not create the match worlds " + overworldName + " / " + netherName);
        }
        for (World world : new World[]{overworld, nether}) {
            world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
            world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
            world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
            world.setGameRule(GameRule.NATURAL_REGENERATION, false);
            world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, true);
            world.setGameRule(GameRule.FALL_DAMAGE, true);
            world.setGameRule(GameRule.LOCATOR_BAR, false);
            world.setAutoSave(false);
        }
        overworld.setTime(6000L);
        plugin.console(Level.INFO, plugin.i18n.trText("console.worlds_created", overworldName, netherName));
    }

    /**
     * Creates the next match world while players wait in the lobby, then loads its spawn chunks
     * asynchronously. {@link #adopt(int)} uses it when the match starts.
     */
    public void prepare(int matchId) {
        if (overworld != null) {
            return;
        }
        create(matchId);
        preparedMatchId = matchId;
        preloadSpawnChunks();
    }

    /** Takes over a world prepared for this match id; false when the caller must create one. */
    public boolean adopt(int matchId) {
        if (preparedMatchId != matchId || overworld == null) {
            return false;
        }
        preparedMatchId = -1;
        return true;
    }

    private void preloadSpawnChunks() {
        if (overworld == null) {
            return;
        }
        org.bukkit.Location spawn = overworld.getSpawnLocation();
        int centerX = spawn.getBlockX() >> 4;
        int centerZ = spawn.getBlockZ() >> 4;
        int radius = 3;
        for (int cx = centerX - radius; cx <= centerX + radius; cx++) {
            for (int cz = centerZ - radius; cz <= centerZ + radius; cz++) {
                overworld.getChunkAtAsync(cx, cz, true, chunk -> {
                });
            }
        }
    }

    public void delete() {
        for (World world : new World[]{overworld, nether}) {
            if (world == null) {
                continue;
            }
            File folder = world.getWorldFolder();
            for (var player : world.getPlayers()) {
                player.teleport(lobbyFallback(player));
            }
            if (!Bukkit.unloadWorld(world, false)) {
                plugin.console(Level.WARNING, plugin.i18n.trText("console.world_unload_failed", world.getName()));
                continue;
            }
            deleteFolder(folder);
        }
        overworld = null;
        nether = null;
        preparedMatchId = -1;
    }

    private org.bukkit.Location lobbyFallback(org.bukkit.entity.Player player) {
        if (plugin.gameManager == null) {
            return player.getWorld().getSpawnLocation();
        }
        org.bukkit.Location spawn = plugin.gameManager.getLobbyManager().spawn();
        if (spawn == null) {
            List<World> worlds = Bukkit.getWorlds();
            spawn = worlds.isEmpty() ? null : worlds.get(0).getSpawnLocation();
        }
        return spawn != null ? spawn : player.getWorld().getSpawnLocation();
    }

    /** Removes world folders left behind by a crash. Must run before any match world is created. */
    public void deleteStaleWorlds() {
        File container = Bukkit.getWorldContainer();
        File[] children = container.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (!child.isDirectory() || !child.getName().startsWith(PREFIX)) {
                continue;
            }
            if (Bukkit.getWorld(child.getName()) != null) {
                continue;
            }
            plugin.console(Level.INFO, plugin.i18n.trText("console.stale_world_removed", child.getName()));
            deleteFolder(child);
        }
    }

    private void deleteFolder(File folder) {
        if (folder == null || !folder.isDirectory()) {
            return;
        }
        try (Stream<Path> paths = Files.walk(folder.toPath())) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.delete(path);
                } catch (IOException e) {
                    String consoleMessage = plugin.i18n.trText("console.delete_failed", path);
                    plugin.console(Level.WARNING, consoleMessage);
                    plugin.getLogger().log(Level.WARNING, consoleMessage, e);
                }
            });
        } catch (IOException e) {
            String consoleMessage = plugin.i18n.trText("console.delete_failed", folder);
            plugin.console(Level.WARNING, consoleMessage);
            plugin.getLogger().log(Level.WARNING, consoleMessage, e);
        }
    }
}
