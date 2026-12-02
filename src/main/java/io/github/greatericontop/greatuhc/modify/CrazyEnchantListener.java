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
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

/** crazy_enchant: the enchanting table always holds a full lapis slot that cannot be taken. */
public class CrazyEnchantListener implements Listener {

    private static final int LAPIS_SLOT = 1;

    private final GreatUHCMain plugin;

    public CrazyEnchantListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    @EventHandler()
    public void onOpen(InventoryOpenEvent event) {
        if (!plugin.gameManager.isActive(Modify.CRAZY_ENCHANT)) {
            return;
        }
        if (event.getInventory().getType() != InventoryType.ENCHANTING) {
            return;
        }
        event.getInventory().setItem(LAPIS_SLOT, new ItemStack(Material.LAPIS_LAZULI, 64));
    }

    @EventHandler()
    public void onClick(InventoryClickEvent event) {
        if (!plugin.gameManager.isActive(Modify.CRAZY_ENCHANT)) {
            return;
        }
        if (event.getInventory().getType() != InventoryType.ENCHANTING) {
            return;
        }
        if (event.getRawSlot() == LAPIS_SLOT) {
            event.setCancelled(true);
        }
    }

    @EventHandler()
    public void onDrag(InventoryDragEvent event) {
        if (!plugin.gameManager.isActive(Modify.CRAZY_ENCHANT)) {
            return;
        }
        if (event.getInventory().getType() != InventoryType.ENCHANTING) {
            return;
        }
        if (event.getRawSlots().contains(LAPIS_SLOT)) {
            event.setCancelled(true);
        }
    }
}
