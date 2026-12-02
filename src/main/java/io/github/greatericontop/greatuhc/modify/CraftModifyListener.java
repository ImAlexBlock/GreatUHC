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
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Crafting-side modifies: better_tools, shallows, no_shield, no_bow, unbreakable. */
public class CraftModifyListener implements Listener {

    private final GreatUHCMain plugin;

    public CraftModifyListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private boolean active(Modify modify) {
        return plugin.gameManager.isActive(modify);
    }

    @EventHandler()
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        if (event.getRecipe() == null) {
            return;
        }
        ItemStack result = event.getInventory().getResult();
        if (result == null || result.getType().isAir()) {
            return;
        }
        Material type = result.getType();

        if (active(Modify.SHALLOWS) && type == Material.FISHING_ROD) {
            event.getInventory().setResult(null);
            return;
        }
        if (active(Modify.NO_SHIELD) && type == Material.SHIELD) {
            event.getInventory().setResult(null);
            return;
        }
        if (active(Modify.NO_BOW) && type == Material.BOW) {
            event.getInventory().setResult(null);
            return;
        }
        if (active(Modify.BETTER_TOOLS) && isTool(type)) {
            ItemMeta meta = result.getItemMeta();
            meta.addEnchant(Enchantment.EFFICIENCY, 3, true);
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            result.setItemMeta(meta);
            event.getInventory().setResult(result);
        }
        if (active(Modify.UNBREAKABLE)) {
            ItemMeta meta = result.getItemMeta();
            meta.setUnbreakable(true);
            result.setItemMeta(meta);
            event.getInventory().setResult(result);
        }
    }

    private boolean isTool(Material material) {
        if (material.getMaxDurability() <= 0) {
            return false;
        }
        String name = material.name();
        return name.endsWith("_PICKAXE") || name.endsWith("_AXE") || name.endsWith("_SHOVEL")
                || name.endsWith("_HOE") || material == Material.SHEARS;
    }
}
