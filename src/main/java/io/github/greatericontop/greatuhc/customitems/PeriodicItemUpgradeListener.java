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

import io.github.greatericontop.greatuhc.game.GamePhase;
import io.github.greatericontop.greatuhc.game.GameManager;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class PeriodicItemUpgradeListener implements Listener {

    private GameManager gameManager;
    public PeriodicItemUpgradeListener(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onAnyInteract(PlayerInteractEvent event) {
        ItemStack mainHandItem = event.getPlayer().getInventory().getItemInMainHand();
        ItemMeta im = mainHandItem.getItemMeta();
        if (im == null)  return;

        int pvpTime = gameManager.getPlugin().getConfig().getInt("pvp_time");

        if (im.getPersistentDataContainer().has(new NamespacedKey("uhc", "apprentice_sword"), PersistentDataType.INTEGER)) {
            int previousLevel = im.getEnchantLevel(Enchantment.SHARPNESS);
            im.removeEnchant(Enchantment.SHARPNESS);
            if (gameManager.getCurrentPhase() == GamePhase.DEATHMATCH) {
                im.addEnchant(Enchantment.SHARPNESS, 3, true);
                if (previousLevel != 3) {
                    event.getPlayer().sendMessage(gameManager.getPlugin().i18n.trPlain("item.apprentice_sword.upgrade3"));
                }
            } else if (gameManager.getCurrentPhase() == GamePhase.PVP && gameManager.getTicksLeft() < pvpTime-12000) {
                im.addEnchant(Enchantment.SHARPNESS, 2, true);
                if (previousLevel != 2) {
                    event.getPlayer().sendMessage(gameManager.getPlugin().i18n.trPlain("item.apprentice_sword.upgrade2"));
                }
            } else if (gameManager.getCurrentPhase() == GamePhase.PVP) {
                im.addEnchant(Enchantment.SHARPNESS, 1, true);
                if (previousLevel != 1) {
                    event.getPlayer().sendMessage(gameManager.getPlugin().i18n.trPlain("item.apprentice_sword.upgrade1"));
                }
            }
            mainHandItem.setItemMeta(im);
        }

        if (im.getPersistentDataContainer().has(new NamespacedKey("uhc", "apprentice_bow"), PersistentDataType.INTEGER)) {
            int previousLevel = im.getEnchantLevel(Enchantment.POWER);
            im.removeEnchant(Enchantment.POWER);
            if (gameManager.getCurrentPhase() == GamePhase.DEATHMATCH) {
                im.addEnchant(Enchantment.POWER, 2, true);
                if (previousLevel != 2) {
                    event.getPlayer().sendMessage(gameManager.getPlugin().i18n.trPlain("item.apprentice_bow.upgrade2"));
                }
            } else if (gameManager.getCurrentPhase() == GamePhase.PVP && gameManager.getTicksLeft() < pvpTime-12000) {
                im.addEnchant(Enchantment.POWER, 1, true);
                if (previousLevel != 1) {
                    event.getPlayer().sendMessage(gameManager.getPlugin().i18n.trPlain("item.apprentice_bow.upgrade1"));
                }
            }
            mainHandItem.setItemMeta(im);
        }
    }

}
