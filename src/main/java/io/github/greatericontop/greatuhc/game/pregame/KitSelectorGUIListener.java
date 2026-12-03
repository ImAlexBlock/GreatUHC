package io.github.greatericontop.greatuhc.game.pregame;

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
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Kit selector GUI. Only the kits enabled in the config are shown, packed from slot 0 upwards.
 */
public class KitSelectorGUIListener implements Listener {

    private final GreatUHCMain plugin;
    private final PreGameManager manager;
    private final NamespacedKey selectorKey;

    private static final Material[] KIT_ICONS = {
            Material.LEATHER_CHESTPLATE, Material.STONE_PICKAXE, Material.VINE, Material.ENCHANTING_TABLE,
            Material.BOW, Material.LAVA_BUCKET, Material.ZOMBIE_HEAD, Material.END_PORTAL_FRAME,
    };

    public KitSelectorGUIListener(GreatUHCMain plugin, PreGameManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        this.selectorKey = new NamespacedKey("uhc", "kit_selector");
    }

    private Component title() {
        return plugin.i18n.tr("kit.menu_title");
    }

    @EventHandler()
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack heldItem = event.getPlayer().getInventory().getItemInMainHand();
        ItemMeta im = heldItem.getItemMeta();
        if (im == null) {
            return;
        }
        if (im.getPersistentDataContainer().has(selectorKey, PersistentDataType.BYTE)) {
            event.setCancelled(true);
            openKitSelector(event.getPlayer());
        }
    }

    private ItemStack kitIcon(PreGameManager.Kit kit, PreGameManager.Kit selected) {
        ItemStack stack = new ItemStack(KIT_ICONS[kit.ordinal()], 1);
        ItemMeta im = stack.getItemMeta();
        im.displayName(plugin.i18n.tr("kit." + kit.name().toLowerCase() + ".name"));
        im.lore(plugin.i18n.trList("kit." + kit.name().toLowerCase() + ".lore"));
        if (kit == selected) {
            // Glint marks the chosen kit; the enchant itself stays hidden.
            im.addEnchant(Enchantment.UNBREAKING, 1, true);
            im.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        stack.setItemMeta(im);
        return stack;
    }

    public void openKitSelector(Player player) {
        List<PreGameManager.Kit> kits = manager.getEnabledKits();
        int rows = Math.max(1, Math.min(6, (kits.size() + 8) / 9));
        Inventory gui = Bukkit.createInventory(player, rows * 9, title());
        PreGameManager.Kit selected = manager.getChosenKit(player.getUniqueId());
        for (int slot = 0; slot < kits.size(); slot++) {
            gui.setItem(slot, kitIcon(kits.get(slot), selected));
        }
        player.openInventory(gui);
    }

    @EventHandler()
    public void onInventoryClick(InventoryClickEvent event) {
        if (!event.getView().title().equals(title())) {
            return;
        }
        event.setCancelled(true);
        if (!event.getView().getTopInventory().equals(event.getClickedInventory())) {
            return;
        }
        List<PreGameManager.Kit> kits = manager.getEnabledKits();
        int slot = event.getSlot();
        if (slot < 0 || slot >= kits.size()) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        PreGameManager.Kit clicked = kits.get(slot);
        if (clicked == manager.getChosenKit(player.getUniqueId())) {
            return; // already selected: no message, no sound
        }
        manager.setPlayerKit(player.getUniqueId(), clicked);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0F, 1.0F);
        player.sendMessage(plugin.i18n.tr("kit.selected",
                plugin.i18n.trPlain("kit." + clicked.name().toLowerCase() + ".name")));
        openKitSelector(player);
    }

    /** Item the player uses to open the selector. */
    public static ItemStack buildSelectorItem(GreatUHCMain plugin) {
        ItemStack stack = new ItemStack(Material.DIAMOND, 1);
        ItemMeta im = stack.getItemMeta();
        im.displayName(plugin.i18n.itemName("kit.selector_item", "kit.selector_hint"));
        im.getPersistentDataContainer().set(new NamespacedKey("uhc", "kit_selector"), PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(im);
        return stack;
    }
}
