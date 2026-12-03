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

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/*
 * Custom item identity lives in the "uhc:item_id" persistent data key, so it never shows in the tooltip.
 * Items crafted before the move to persistent data still carry the old first lore line ("id: NAME"),
 * so hasId falls back to that line. See Crafts for every item that carries an id.
 */
public class ItemIdUtil {

    private static final NamespacedKey ITEM_ID = new NamespacedKey("uhc", "item_id");

    /** Stores the id on the item. The caller passes the value without the "id: " prefix. */
    public static void setId(ItemMeta im, String id) {
        im.getPersistentDataContainer().set(ITEM_ID, PersistentDataType.STRING, id);
    }

    /** True for any item this plugin identified, so behaviour guards can match every custom item. */
    public static boolean isCustomItem(ItemStack item) {
        if (item == null)  return false;
        ItemMeta im = item.getItemMeta();
        if (im == null)  return false;
        if (im.getPersistentDataContainer().has(ITEM_ID, PersistentDataType.STRING)) {
            return true;
        }
        List<String> lore = im.getLore();
        return lore != null && !lore.isEmpty() && lore.get(0).startsWith("id: ");
    }

    public static boolean hasId(ItemStack item, String id) {
        if (item == null)  return false;
        ItemMeta im = item.getItemMeta();
        if (im == null)  return false;
        String bare = id.startsWith("id: ") ? id.substring(4) : id;
        String stored = im.getPersistentDataContainer().get(ITEM_ID, PersistentDataType.STRING);
        if (stored != null) {
            return stored.equals(bare);
        }
        List<String> lore = im.getLore();
        return lore != null && !lore.isEmpty() && lore.get(0).equalsIgnoreCase("id: " + bare);
    }

}
