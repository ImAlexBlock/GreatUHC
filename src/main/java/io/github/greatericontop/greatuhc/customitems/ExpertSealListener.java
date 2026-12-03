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

import io.github.greatericontop.greatuhc.GreatUHCMain;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;

/*
 * Expert Seal: move it over an enchanted item to raise every enchantment by one level.
 * Any item can only be upgraded once. Consumes one seal.
 * Ported from WeaponMaster.
 */
public class ExpertSealListener implements Listener {

    private final GreatUHCMain plugin;

    public ExpertSealListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }
    private static final NamespacedKey EXPERT_SEAL_KEY = new NamespacedKey("uhc", "expert_seal");

    @EventHandler()
    public void onExpertSeal(InventoryClickEvent event) {
        if (event.getCurrentItem() == null || event.getCurrentItem().getType() == Material.AIR)  return;
        if (event.getCursor() == null || event.getCursor().getType() == Material.AIR)  return;
        if (!(event.getWhoClicked() instanceof Player player))  return;
        if (!ItemIdUtil.hasId(event.getCursor(), "id: EXPERT_SEAL"))  return;

        ItemStack target = event.getCurrentItem();
        ItemMeta targetItem = target.getItemMeta();
        if (targetItem == null || !targetItem.hasEnchants()) {
            player.sendMessage(plugin.i18n.trPlain("item.expert_seal.invalid"));
            return;
        }
        if (targetItem.getPersistentDataContainer().has(EXPERT_SEAL_KEY, PersistentDataType.INTEGER)) {
            player.sendMessage(plugin.i18n.trPlain("item.expert_seal.once"));
            return;
        }
        Map<Enchantment, Integer> enchants = targetItem.getEnchants();
        for (Enchantment enchant : enchants.keySet()) {
            targetItem.addEnchant(enchant, enchants.get(enchant) + 1, true);
        }
        targetItem.getPersistentDataContainer().set(EXPERT_SEAL_KEY, PersistentDataType.INTEGER, 1);
        target.setItemMeta(targetItem);

        ItemStack cursor = event.getCursor();
        if (cursor.getAmount() <= 1) {
            event.setCursor(new ItemStack(Material.AIR));
        } else {
            cursor.setAmount(cursor.getAmount() - 1);
            event.setCursor(cursor);
        }
        event.setCancelled(true);
        player.updateInventory();
        player.sendMessage(plugin.i18n.trPlain("item.expert_seal.success"));
    }

}
