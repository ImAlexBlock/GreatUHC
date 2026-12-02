package io.github.greatericontop.greatuhc.modify;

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
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;

/** golden_leaves: any leaf has a small chance to drop a golden apple, except leaves placed by players. */
public class GoldenLeavesListener implements Listener {

    private final GreatUHCMain plugin;
    private final Set<String> placedLeaves = new HashSet<>();

    public GoldenLeavesListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public void clear() {
        placedLeaves.clear();
    }

    @EventHandler()
    public void onPlace(BlockPlaceEvent event) {
        if (!plugin.gameManager.isActive(Modify.GOLDEN_LEAVES)) {
            return;
        }
        if (event.getBlockPlaced().getType().name().endsWith("_LEAVES")) {
            placedLeaves.add(key(event.getBlockPlaced().getLocation()));
        }
    }

    @EventHandler()
    public void onBreak(BlockBreakEvent event) {
        if (!event.getBlock().getType().name().endsWith("_LEAVES")) {
            return;
        }
        // Always release the entry, otherwise leaves remembered in an earlier match leak.
        if (placedLeaves.remove(key(event.getBlock().getLocation()))) {
            return;
        }
        if (!plugin.gameManager.isActive(Modify.GOLDEN_LEAVES)) {
            return;
        }
        if (Math.random() < plugin.modifyManager.goldenLeavesChance()) {
            event.getBlock().getWorld().dropItemNaturally(
                    event.getBlock().getLocation().add(0.5, 0.5, 0.5), new ItemStack(Material.GOLDEN_APPLE, 1));
        }
    }

    private String key(org.bukkit.Location location) {
        return location.getWorld().getName() + ':' + location.getBlockX() + ':' + location.getBlockY() + ':' + location.getBlockZ();
    }
}
