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
import io.github.greatericontop.greatuhc.util.GameUtils;
import io.github.greatericontop.greatuhc.util.OpenSimplex2;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Random;

public class DeathmatchPeriod {
    private static final int[] dx = {2, -2, 0, 0};
    private static final int[] dz = {0, 0, 2, -2};
    private static final double ANGLE_CONVERSION = Math.PI / 16.0; // convert number (0-31) to radians (0-2pi)
    private static final BlockFace[] faces = {BlockFace.EAST, BlockFace.WEST, BlockFace.SOUTH, BlockFace.NORTH};
    private static final Material[] stoneTopMaterials = {
            Material.STONE, Material.STONE, Material.STONE, Material.STONE, Material.STONE,
            Material.MOSSY_COBBLESTONE, Material.COBBLESTONE, Material.COBBLESTONE, Material.COBBLESTONE,
            Material.STONE_BRICKS
    };
    private static final Material[] sandTopMaterials = {
            Material.SANDSTONE, Material.SANDSTONE, Material.SANDSTONE, Material.SANDSTONE,
            Material.SAND, Material.SAND, Material.SAND, Material.SAND, Material.SAND,
            Material.RED_SAND, Material.RED_SANDSTONE,
    };

    private static final int XZ_OFFSET = 2000; // (0, 0) of deathmatch arena is (2000, 2000) in the overworld
    private static final int MAX_WORLD_HEIGHT = 319;
    /** Columns written per tick by the warm-up build, so PVP never eats the whole arena in one tick. */
    private static final int COLUMNS_PER_TICK = 400;
    /** Arena preparation starts this many ticks (one minute) before the deathmatch phase. */
    public static final int PRELOAD_LEAD_TICKS = 1200;

    /** Arena warm-up started during PVP; null once the deathmatch build takes it over. */
    private static ArenaBuilder pendingArena;

    /**
     * Loads the arena chunks off the main thread and builds the terrain while PVP runs. Called when PVP
     * starts so the deathmatch transition only has to finish the remaining columns.
     */
    public static void preload(GameManager gameManager) {
        World overworld = gameManager.getOverworld();
        if (overworld == null || (pendingArena != null && pendingArena.world == overworld)) {
            return;
        }
        reset();
        pendingArena = new ArenaBuilder(gameManager, overworld);
        pendingArena.loadChunksAsync();
    }

    /** Stops a warm-up that no longer belongs to a running deathmatch (match end, world deletion). */
    public static void reset() {
        if (pendingArena != null) {
            pendingArena.cancel();
            pendingArena = null;
        }
    }

    public static void start(GameManager gameManager) {
        World overworld = gameManager.getOverworld();
        GreatUHCMain plugin = gameManager.getPlugin();
        Random random = new Random();
        FileConfiguration config = plugin.getConfig();

        Bukkit.broadcast(plugin.i18n.tr("game.deathmatch"));

        // Re-enable day-night cycle
        overworld.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, true);

        // Borders
        overworld.getWorldBorder().setCenter(XZ_OFFSET, XZ_OFFSET);
        overworld.getWorldBorder().setSize(config.getDouble("deathmatch_border_start"));
        new BukkitRunnable() {
            public void run() {
                overworld.getWorldBorder().setSize(
                        config.getDouble("deathmatch_border_end"),
                        config.getLong("deathmatch_border_shrink_time"));
            }
        }.runTaskLater(plugin, config.getLong("deathmatch_border_shrink_after"));

        // Setup world for deathmatch
        // The chunks and terrain were prepared during PVP. Anything left (debug jump, short PVP)
        // is finished synchronously here.
        ArenaBuilder arena = pendingArena;
        if (arena == null || arena.world != overworld) {
            arena = new ArenaBuilder(gameManager, overworld);
        }
        arena.finishNow();
        pendingArena = null;

        int PYRAMID_HEIGHT = config.getInt("deathmatch_gen.pyramid_height");
        double DIAMOND_CHANCE = config.getDouble("deathmatch_gen.diamond_chance");
        int DEATHMATCH_WORLD_HEIGHT = config.getInt("deathmatch_gen.deathmatch_world_height");
        int eligibleAmountPlaced = 0, debugAmountDiamond = 0;
        for (int x = -PYRAMID_HEIGHT + 1; x <= PYRAMID_HEIGHT - 1; x++) {
            for (int z = -PYRAMID_HEIGHT + 1; z <= PYRAMID_HEIGHT - 1; z++) {
                int yMax = PYRAMID_HEIGHT - Math.max(Math.abs(x), Math.abs(z));
                for (int deltaY = 1; deltaY <= yMax; deltaY++) {
                    Block block = overworld.getBlockAt(x + XZ_OFFSET, DEATHMATCH_WORLD_HEIGHT + deltaY, z + XZ_OFFSET);
                    if (block.getType() != Material.BEDROCK) {
                        boolean isOre = deltaY != yMax && random.nextDouble() < DIAMOND_CHANCE;
                        block.setType(isOre ? Material.DIAMOND_ORE : Material.SMOOTH_SANDSTONE, false);
                        debugAmountDiamond += isOre ? 1 : 0;
                        eligibleAmountPlaced += deltaY != yMax ? 1 : 0;
                    }
                }
            }
        }
        // Middle Chests
        int chestWithGoldApple = random.nextInt(4);
        for (int chestNum = 0; chestNum < 4; chestNum++) {
            Block chestBlock = overworld.getBlockAt(dx[chestNum] + XZ_OFFSET, DEATHMATCH_WORLD_HEIGHT + PYRAMID_HEIGHT - 1, dz[chestNum] + XZ_OFFSET);
            chestBlock.setType(Material.CHEST, false);
            org.bukkit.block.Chest chest = (org.bukkit.block.Chest) chestBlock.getState();
            org.bukkit.block.data.type.Chest chestData = (org.bukkit.block.data.type.Chest) chestBlock.getBlockData();
            chestData.setFacing(faces[chestNum]);
            chestBlock.setBlockData(chestData);
            Inventory inv = chest.getInventory();
            int[] chestItems = GameUtils.shuffleChest(random);
            if (chestNum == chestWithGoldApple) {
                inv.setItem(chestItems[0], new ItemStack(Material.GOLDEN_APPLE, 1));
            }
            inv.setItem(chestItems[1], new ItemStack(Material.APPLE, 1));
            inv.setItem(chestItems[2], new ItemStack(Material.OAK_LOG, 8));
            inv.setItem(chestItems[3], new ItemStack(Material.COAL, 1));
            inv.setItem(chestItems[4], new ItemStack(Material.STICK, 1));
            inv.setItem(chestItems[5], new ItemStack(Material.ARROW, 12));
            inv.setItem(chestItems[6], new ItemStack(Material.ARROW, 12));
        }

        // Player initialization & spreading
        double SPREAD_RADIUS = config.getDouble("deathmatch_spread_radius");
        java.util.List<Player> alive = gameManager.getAlivePlayers();
        java.util.List<java.util.List<Player>> groups = plugin.teamManager.aliveGroups(alive);
        if (alive.size() > 32) {
            Bukkit.broadcast(plugin.i18n.tr("game.spread_fallback"));
            GameUtils.spreadGroups(overworld, XZ_OFFSET, XZ_OFFSET, 8, SPREAD_RADIUS, groups);
        } else {
            // One ring position per group, so a team starts the deathmatch together.
            int[] positions = GameUtils.shufflePositions(random);
            int i = 0;
            for (java.util.List<Player> group : groups) {
                for (Player player : group) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 200, 4));
                }
                int x = (int) Math.round(SPREAD_RADIUS * Math.cos(positions[i]*ANGLE_CONVERSION));
                int z = (int) Math.round(SPREAD_RADIUS * Math.sin(positions[i]*ANGLE_CONVERSION));
                Location top = new Location(overworld, x + XZ_OFFSET, overworld.getHighestBlockYAt(x + XZ_OFFSET, z + XZ_OFFSET), z + XZ_OFFSET);
                top.getBlock().setType(Material.QUARTZ_BLOCK);
                Location anchor = top.clone().add(0.5, 1.0, 0.5);
                for (int member = 1; member < group.size(); member++) {
                    Location spot = GameUtils.memberSpot(overworld, anchor, member);
                    org.bukkit.block.Block below = spot.clone().subtract(0, 1, 0).getBlock();
                    if (below.getType().isAir()) {
                        below.setType(Material.QUARTZ_BLOCK);
                    }
                }
                GameUtils.placeGroup(overworld, anchor, group);

                i++;
            }
        }

        // Only living participants are frozen; spectators keep flying.
        GameUtils.freezePlayers(plugin, 200);
    }

    /**
     * Builds one match's arena: precomputes the noise terrain, loads every arena chunk asynchronously,
     * then writes a bounded number of columns per tick.
     */
    private static final class ArenaBuilder {
        private final GameManager gameManager;
        private final GreatUHCMain plugin;
        private final World world;
        private final int radius;
        private final int span;
        private final int totalColumns;
        private final int worldBaseY;
        private final int maxDeltaY;
        private final int minChunkX;
        private final int minChunkZ;
        private final int chunkCountX;
        private final int chunkCountZ;
        private final int[] heights;
        private final Material[] tops;

        private int cursor;
        private int chunksRemaining;
        private boolean chunksLoaded;
        private boolean finished;
        private boolean cancelled;
        private BukkitRunnable builderTask;

        ArenaBuilder(GameManager gameManager, World world) {
            this.gameManager = gameManager;
            this.plugin = gameManager.getPlugin();
            this.world = world;

            FileConfiguration config = plugin.getConfig();
            radius = config.getInt("deathmatch_gen.radius");
            double xzScale = config.getDouble("deathmatch_gen.xz_noise_scale");
            int extraDistanceThreshold = config.getInt("deathmatch_gen.extra_distance_threshold");
            double blockSelectionScale = config.getDouble("deathmatch_gen.block_selection_noise_scale");
            int terrainHeight = config.getInt("deathmatch_gen.terrain_height");
            double extraA = config.getDouble("deathmatch_gen.extra_a");
            double extraB = config.getDouble("deathmatch_gen.extra_b");
            double extraDistanceScale = radius - extraDistanceThreshold;
            worldBaseY = config.getInt("deathmatch_gen.deathmatch_world_height");
            maxDeltaY = MAX_WORLD_HEIGHT - worldBaseY;

            span = radius * 2 + 1;
            totalColumns = span * span;
            heights = new int[totalColumns];
            tops = new Material[totalColumns];
            minChunkX = (XZ_OFFSET - radius) >> 4;
            minChunkZ = (XZ_OFFSET - radius) >> 4;
            chunkCountX = (((XZ_OFFSET + radius) >> 4) - minChunkX) + 1;
            chunkCountZ = (((XZ_OFFSET + radius) >> 4) - minChunkZ) + 1;

            Random random = new Random();
            long seedTerrain = random.nextLong();
            long seedTop = random.nextLong();
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    int index = (x + radius) * span + (z + radius);
                    double noise = OpenSimplex2.noise2(seedTerrain, x / xzScale, z / xzScale) * 0.5 + 0.5;
                    // height suddenly begins to increase when past the world border
                    int extraDistance = Math.max(Math.abs(x), Math.abs(z)) - extraDistanceThreshold;
                    if (extraDistance > 0) {
                        double distMul = extraDistance / extraDistanceScale;
                        noise += extraA * Math.pow(distMul, 1.4) + extraB * distMul;
                    }
                    heights[index] = (int) (terrainHeight * noise) + 1;

                    double noiseTop = OpenSimplex2.noise2(seedTop, x / blockSelectionScale, z / blockSelectionScale) * 0.5 + 0.5;
                    if (noiseTop < 0.4 || (random.nextDouble() < 0.5 && noiseTop < 0.5)) {
                        tops[index] = stoneTopMaterials[random.nextInt(stoneTopMaterials.length)];
                    } else if (noiseTop < 0.75 || (random.nextDouble() < 0.5 && noiseTop < 0.85)) {
                        tops[index] = Material.GRASS_BLOCK;
                    } else {
                        tops[index] = sandTopMaterials[random.nextInt(sandTopMaterials.length)];
                    }
                }
            }
        }

        void loadChunksAsync() {
            chunksRemaining = chunkCountX * chunkCountZ;
            for (int chunkX = minChunkX; chunkX < minChunkX + chunkCountX; chunkX++) {
                for (int chunkZ = minChunkZ; chunkZ < minChunkZ + chunkCountZ; chunkZ++) {
                    final int cx = chunkX;
                    final int cz = chunkZ;
                    world.getChunkAtAsync(cx, cz, true, chunk -> onChunkLoaded(cx, cz, chunk));
                }
            }
        }

        private void onChunkLoaded(int cx, int cz, org.bukkit.Chunk chunk) {
            if (cancelled || finished || !isCurrentWorld()) {
                return;
            }
            if (chunk != null) {
                // Keep the arena resident between PVP and the deathmatch start.
                world.setChunkForceLoaded(cx, cz, true);
            }
            if (--chunksRemaining <= 0) {
                chunksLoaded = true;
                startIncremental();
            }
        }

        private void startIncremental() {
            if (cancelled || finished || !isCurrentWorld()) {
                return;
            }
            builderTask = new BukkitRunnable() {
                @Override
                public void run() {
                    if (cancelled || !isCurrentWorld()) {
                        cancel();
                        return;
                    }
                    for (int i = 0; i < COLUMNS_PER_TICK && cursor < totalColumns; i++) {
                        writeColumn(cursor++);
                    }
                    if (cursor >= totalColumns) {
                        cancel();
                    }
                }
            };
            builderTask.runTaskTimer(plugin, 1L, 1L);
        }

        /** Loads any missing chunks and writes the remaining columns on the main thread. */
        void finishNow() {
            cancelTask();
            if (!chunksLoaded) {
                for (int cx = minChunkX; cx < minChunkX + chunkCountX; cx++) {
                    for (int cz = minChunkZ; cz < minChunkZ + chunkCountZ; cz++) {
                        world.getChunkAt(cx, cz);
                        world.setChunkForceLoaded(cx, cz, true);
                    }
                }
                chunksLoaded = true;
            }
            while (cursor < totalColumns) {
                writeColumn(cursor++);
            }
            finished = true;
        }

        private void writeColumn(int index) {
            int x = index / span - radius;
            int z = index % span - radius;
            int height = heights[index];
            Material top = tops[index];
            for (int y = 0; y <= maxDeltaY; y++) {
                Material material;
                if (y == 0) {
                    material = Material.BEDROCK;
                } else if (y == height) {
                    material = top;
                } else if (y < height) {
                    material = Material.STONE;
                } else {
                    material = Material.AIR;
                }
                Block block = world.getBlockAt(x + XZ_OFFSET, y + worldBaseY, z + XZ_OFFSET);
                if (block.getType() != material) {
                    block.setType(material, false);
                }
            }
        }

        private boolean isCurrentWorld() {
            return plugin.isEnabled() && gameManager.getOverworld() == world;
        }

        void cancel() {
            cancelled = true;
            cancelTask();
        }

        private void cancelTask() {
            if (builderTask != null) {
                builderTask.cancel();
                builderTask = null;
            }
        }
    }
}
