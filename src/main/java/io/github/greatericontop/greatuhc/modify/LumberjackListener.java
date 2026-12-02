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
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** lumberjack: breaking one log breaks the whole tree, one durability per block. */
public class LumberjackListener implements Listener {

    private static final int MAX_BLOCKS = 256;

    private final GreatUHCMain plugin;

    public LumberjackListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    // MONITOR: the tree break must not run when another plugin cancelled the original break, so this handler
    // has to see the final cancellation state.
    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onBlockBreak(BlockBreakEvent event) {
        if (event.isCancelled()) {
            return;
        }
        if (!plugin.gameManager.isActive(Modify.LUMBERJACK)) {
            return;
        }
        Block origin = event.getBlock();
        if (!isLog(origin.getType())) {
            return;
        }
        Player player = event.getPlayer();
        String family = family(origin.getType());
        ItemStack tool = player.getInventory().getItemInMainHand();

        Set<Block> visited = new HashSet<>();
        visited.add(origin);
        ArrayDeque<Block> queue = new ArrayDeque<>();
        queue.add(origin);
        int placed = 0;
        while (!queue.isEmpty() && placed < MAX_BLOCKS) {
            Block current = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
              for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) {
                    continue;
                }
                Block neighbour = current.getRelative(dx, dy, dz);
                if (!visited.add(neighbour)) {
                    continue;
                }
                if (!isLog(neighbour.getType()) || !family(neighbour.getType()).equals(family)) {
                    continue;
                }
                if (tool.getType().getMaxDurability() > 0 && tool.getDurability() >= tool.getType().getMaxDurability()) {
                    return;
                }
                neighbour.breakNaturally(tool);
                if (tool.getType().getMaxDurability() > 0) {
                    tool.damage(1, player);
                    if (tool.getAmount() <= 0 || tool.getType().isAir()) {
                        // The tool broke: stop chopping instead of continuing with an empty hand.
                        return;
                    }
                }
                placed++;
                queue.add(neighbour);
                if (placed >= MAX_BLOCKS) {
                    break;
                }
              }
              }
            }
        }
    }

    private boolean isLog(Material material) {
        String name = material.name();
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM")
                || name.endsWith("_HYPHAE");
    }

    private String family(Material material) {
        String name = material.name();
        int index = name.indexOf('_');
        return index < 0 ? name : name.substring(0, index);
    }
}
