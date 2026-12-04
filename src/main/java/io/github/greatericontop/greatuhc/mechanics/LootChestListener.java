package io.github.greatericontop.greatuhc.mechanics;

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
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.data.type.Chest;
import org.bukkit.entity.Display;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Deaths turn into a chest that holds the loot for a limited time, with a hologram counting down.
 *
 * <p>The chest blocks are decorative: the contents live in a virtual inventory so that hoppers, break attempts and
 * world edits cannot duplicate or steal the loot early.
 */
public class LootChestListener implements Listener {

    private static final int SINGLE_SIZE = 27;
    private static final int DOUBLE_SIZE = 54;
    /** Offsets within the 3x3x3 search box, nearest to the death block first. */
    private static final int[][] SEARCH_OFFSETS = searchOffsets();

    private static final class Loot {
        final List<Location> blocks = new ArrayList<>();
        Inventory inventory;
        DeathInfo info;
        long expireTick;
        TextDisplay display;
    }

    /** Simple death details shown on the chest hologram. */
    public record DeathInfo(String victim, String cause, String killer) {
    }

    private final GreatUHCMain plugin;
    private final Map<Location, Loot> byBlock = new HashMap<>();
    private final List<Loot> active = new ArrayList<>();
    private long clock;

    public LootChestListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public int expireSeconds() {
        return Math.max(1, plugin.getConfig().getInt("loot_chest.expire_seconds", 180));
    }

    /** Creates the chest for a death. Returns false when no chest could be placed and items were dropped instead. */
    public boolean create(Location deathLocation, List<ItemStack> items, DeathInfo info) {
        if (deathLocation == null || deathLocation.getWorld() == null) {
            return false;
        }
        Location base = findPlacement(deathLocation);
        World world = base.getWorld();
        boolean doubleChest = items.size() > SINGLE_SIZE;

        List<Location> blocks = new ArrayList<>();
        BlockFace doubleFacing = null;
        if (doubleChest) {
            BlockFace neighbor = findDoubleChestNeighbor(base);
            if (neighbor != null) {
                blocks.add(base);
                blocks.add(base.getBlock().getRelative(neighbor).getLocation());
                doubleFacing = doubleChestFacing(neighbor);
            }
        }
        if (blocks.isEmpty()) {
            blocks.add(base);
        }

        Loot loot = new Loot();
        loot.info = info == null
                ? new DeathInfo("", plugin.i18n.trText("death.cause.unknown"), null)
                : info;
        loot.inventory = Bukkit.createInventory(null, blocks.size() > 1 ? DOUBLE_SIZE : SINGLE_SIZE,
                plugin.i18n.tr("loot_chest.title"));
        int slot = 0;
        List<ItemStack> overflow = new ArrayList<>();
        for (ItemStack stack : items) {
            if (slot >= loot.inventory.getSize()) {
                overflow.add(stack);
            } else {
                loot.inventory.setItem(slot++, stack);
            }
        }
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i).getBlock();
            block.setType(Material.CHEST, false);
            if (block.getBlockData() instanceof Chest chestData) {
                chestData.setFacing(doubleFacing == null ? BlockFace.NORTH : doubleFacing);
                if (blocks.size() > 1) {
                    chestData.setType(i == 0 ? Chest.Type.RIGHT : Chest.Type.LEFT);
                }
                block.setBlockData(chestData, false);
            }
            loot.blocks.add(block.getLocation());
            byBlock.put(block.getLocation(), loot);
        }
        for (ItemStack stack : overflow) {
            world.dropItemNaturally(base, stack);
        }
        loot.expireTick = clock + expireSeconds() * 20L;
        active.add(loot);
        return true;
    }

    /**
     * Facing that makes the base block the RIGHT half pointing at the neighbor.
     * Vanilla links LEFT to the clockwise side of the facing and RIGHT to the
     * counter-clockwise side; the base is RIGHT, so its facing is the neighbor
     * direction turned clockwise.
     */
    private static BlockFace doubleChestFacing(BlockFace neighbor) {
        return switch (neighbor) {
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            case WEST -> BlockFace.NORTH;
            case NORTH -> BlockFace.EAST;
            default -> BlockFace.NORTH;
        };
    }

    /** Returns the adjacent horizontal block that can form the second half, or null. */
    private BlockFace findDoubleChestNeighbor(Location base) {
        BlockFace[] faces = {BlockFace.EAST, BlockFace.WEST, BlockFace.SOUTH, BlockFace.NORTH};
        for (BlockFace face : faces) {
            if (isPlaceable(base.getBlock().getRelative(face))) {
                return face;
            }
        }
        return null;
    }

    /**
     * Picks the block that holds the chest: air or fluid at the death block first, then air or fluid
     * within the surrounding 3x3x3, then the nearest breakable block as a last resort.
     */
    private Location findPlacement(Location deathLocation) {
        World world = deathLocation.getWorld();
        int x = deathLocation.getBlockX();
        int z = deathLocation.getBlockZ();
        int y = Math.max(world.getMinHeight(), Math.min(world.getMaxHeight() - 1, deathLocation.getBlockY()));

        Block center = world.getBlockAt(x, y, z);
        if (isPlaceable(center)) {
            return centered(world, x, y, z);
        }
        for (int[] offset : SEARCH_OFFSETS) {
            int bx = x + offset[0];
            int by = y + offset[1];
            int bz = z + offset[2];
            if (by < world.getMinHeight() || by >= world.getMaxHeight()) {
                continue;
            }
            Block block = world.getBlockAt(bx, by, bz);
            if (isPlaceable(block)) {
                return centered(world, bx, by, bz);
            }
        }
        if (isBreakable(center)) {
            return centered(world, x, y, z);
        }
        for (int[] offset : SEARCH_OFFSETS) {
            int bx = x + offset[0];
            int by = y + offset[1];
            int bz = z + offset[2];
            if (by < world.getMinHeight() || by >= world.getMaxHeight()) {
                continue;
            }
            Block block = world.getBlockAt(bx, by, bz);
            if (isBreakable(block)) {
                return centered(world, bx, by, bz);
            }
        }
        // Bedrock pocket: the chest replaces the death block anyway so the loot is never lost.
        return centered(world, x, y, z);
    }

    private static Location centered(World world, int x, int y, int z) {
        return new Location(world, x + 0.5, y, z + 0.5);
    }

    /** Air and fluids can be replaced without destroying any placed block. */
    private static boolean isPlaceable(Block block) {
        Material type = block.getType();
        return type.isAir() || block.isLiquid() || type == Material.BUBBLE_COLUMN;
    }

    /** Any block a player could remove; bedrock, barriers and other unbreakable blocks are skipped. */
    private boolean isBreakable(Block block) {
        Material type = block.getType();
        return !type.isAir() && !block.isLiquid() && !byBlock.containsKey(block.getLocation())
                && type.getHardness() >= 0.0F;
    }

    private static int[][] searchOffsets() {
        List<int[]> offsets = new ArrayList<>();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) {
                        offsets.add(new int[]{dx, dy, dz});
                    }
                }
            }
        }
        offsets.sort((a, b) -> Integer.compare(
                a[0] * a[0] + a[1] * a[1] + a[2] * a[2],
                b[0] * b[0] + b[1] * b[1] + b[2] * b[2]));
        return offsets.toArray(new int[0][]);
    }

    @EventHandler()
    public void onOpen(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }
        Loot loot = byBlock.get(event.getClickedBlock().getLocation());
        if (loot == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(loot.inventory));
    }

    @EventHandler()
    public void onInventoryOpen(org.bukkit.event.inventory.InventoryOpenEvent event) {
        if (event.getInventory().getHolder() instanceof Container container
                && byBlock.containsKey(container.getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler()
    public void onBreak(BlockBreakEvent event) {
        if (byBlock.containsKey(event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.i18n.tr("loot_chest.locked"));
        }
    }

    @EventHandler()
    public void onHopper(InventoryMoveItemEvent event) {
        if (event.getSource().getHolder() instanceof Container container
                && byBlock.containsKey(container.getLocation())) {
            event.setCancelled(true);
        }
    }

    public void registerRunnable() {
        new BukkitRunnable() {
            public void run() {
                clock += 20;
                List<Loot> expired = new ArrayList<>();
                for (Loot loot : active) {
                    long remainingTicks = loot.expireTick - clock;
                    if (remainingTicks <= 0) {
                        expired.add(loot);
                        continue;
                    }
                    updateDisplay(loot, remainingTicks);
                }
                for (Loot loot : expired) {
                    playExpireEffect(loot);
                    remove(loot);
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private void updateDisplay(Loot loot, long remainingTicks) {
        if (loot.display == null) {
            Location first = loot.blocks.get(0);
            World world = first.getWorld();
            if (world == null) {
                return;
            }
            Location displayLocation = first.clone().add(0.5, 1.6, 0.5);
            loot.display = world.spawn(displayLocation, TextDisplay.class, display -> {
                display.setBillboard(Display.Billboard.CENTER);
                display.setPersistent(false);
                display.setShadowed(true);
            });
        }
        long seconds = (remainingTicks + 19) / 20;
        DeathInfo info = loot.info;
        Component text = plugin.i18n.tr("loot_chest.hologram.victim", info.victim())
                .append(Component.newline())
                .append(plugin.i18n.tr("loot_chest.hologram.cause", info.cause()));
        if (info.killer() != null && !info.killer().isBlank()) {
            text = text.append(Component.newline())
                    .append(plugin.i18n.tr("loot_chest.hologram.killer", info.killer()));
        }
        text = text.append(Component.newline())
                .append(plugin.i18n.tr("loot_chest.hologram.time",
                        String.format("%d:%02d", seconds / 60, seconds % 60)));
        loot.display.text(text);
    }

    /** Cosmetic only: an explosion particle and sound, with no block damage or entity damage. */
    private void playExpireEffect(Loot loot) {
        if (loot.blocks.isEmpty()) {
            return;
        }
        Location center = loot.blocks.get(0).clone().add(0.5, 0.5, 0.5);
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        world.spawnParticle(Particle.EXPLOSION, center, 1);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.8F, 1.2F);
    }

    private void remove(Loot loot) {
        for (HumanEntity viewer : new ArrayList<>(loot.inventory.getViewers())) {
            viewer.closeInventory();
        }
        loot.inventory.clear();
        for (Location location : loot.blocks) {
            byBlock.remove(location);
            Block block = location.getBlock();
            if (block.getType() == Material.CHEST) {
                block.setType(Material.AIR, false);
            }
        }
        if (loot.display != null) {
            loot.display.remove();
            loot.display = null;
        }
        active.remove(loot);
    }

    public void clearAll() {
        for (Loot loot : new ArrayList<>(active)) {
            remove(loot);
        }
        byBlock.clear();
        active.clear();
    }
}
