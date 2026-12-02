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

    private static final class Loot {
        final List<Location> blocks = new ArrayList<>();
        Inventory inventory;
        long expireTick;
        TextDisplay display;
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
    public boolean create(Location deathLocation, List<ItemStack> items) {
        if (deathLocation == null || deathLocation.getWorld() == null) {
            return false;
        }
        Location base = findFreeSpot(deathLocation);
        World world = base.getWorld();
        boolean doubleChest = items.size() > SINGLE_SIZE;

        List<Location> blocks = new ArrayList<>();
        if (doubleChest) {
            blocks.addAll(pickDoubleChestBlocks(base));
        }
        if (blocks.isEmpty()) {
            blocks.add(base);
        }

        Loot loot = new Loot();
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
                chestData.setFacing(BlockFace.NORTH);
                if (blocks.size() > 1) {
                    chestData.setType(i == 0 ? Chest.Type.LEFT : Chest.Type.RIGHT);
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

    private List<Location> pickDoubleChestBlocks(Location base) {
        List<Location> result = new ArrayList<>();
        BlockFace[][] pairs = {
                {BlockFace.EAST, BlockFace.WEST},
                {BlockFace.WEST, BlockFace.EAST},
                {BlockFace.SOUTH, BlockFace.NORTH},
                {BlockFace.NORTH, BlockFace.SOUTH},
        };
        for (BlockFace[] pair : pairs) {
            Block first = base.getBlock().getRelative(pair[0]);
            Block second = base.getBlock().getRelative(pair[1]);
            if (first.getType().isAir() && second.getType().isAir()) {
                result.add(first.getLocation());
                result.add(second.getLocation());
                return result;
            }
        }
        return result;
    }

    /** Moves the location up until two air blocks are free. */
    private Location findFreeSpot(Location deathLocation) {
        Location location = deathLocation.clone();
        World world = location.getWorld();
        int maxY = world.getMaxHeight() - 3;
        if (location.getY() < world.getMinHeight()) {
            location.setY(world.getMinHeight());
        }
        while (location.getY() < maxY) {
            Block block = location.getBlock();
            Block above = block.getRelative(BlockFace.UP);
            if (block.getType().isAir() && above.getType().isAir()) {
                break;
            }
            location.add(0, 1, 0);
        }
        location.setX(location.getBlockX() + 0.5);
        location.setZ(location.getBlockZ() + 0.5);
        location.setY(location.getBlockY());
        return location;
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
        Component text = plugin.i18n.tr("loot_chest.hologram",
                String.format("%d:%02d", seconds / 60, seconds % 60));
        loot.display.text(text);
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
