package io.github.greatericontop.greatuhc.customitems;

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

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/*
 * Custom item identity uses the first lore line ("id: NAME"), same as WeaponMaster did.
 * See Crafts for every item that carries an id.
 */
public class ItemIdUtil {

    public static boolean hasId(ItemStack item, String id) {
        if (item == null)  return false;
        ItemMeta im = item.getItemMeta();
        if (im == null)  return false;
        List<String> lore = im.getLore();
        return lore != null && !lore.isEmpty() && lore.get(0).equalsIgnoreCase(id);
    }

}
