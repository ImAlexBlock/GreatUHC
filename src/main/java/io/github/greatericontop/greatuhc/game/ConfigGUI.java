package io.github.greatericontop.greatuhc.game;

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
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * {@code /uhc config}: a chest GUI of the plugin's admin settings.
 */
public class ConfigGUI implements Listener {

    private static final int SLOT_KIT = 10;
    private static final int SLOT_CRAFTS = 12;
    private static final int SLOT_RELOAD = 14;
    private static final int SLOT_DEBUG = 16;

    private final GreatUHCMain plugin;

    public ConfigGUI(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private Component title() {
        return plugin.i18n.tr("config.gui_title");
    }

    public void open(Player player) {
        Inventory gui = Bukkit.createInventory(player, 27, title());
        gui.setItem(SLOT_KIT, button(Material.NETHERITE_CHESTPLATE, "config.kit", "config.kit_lore"));
        gui.setItem(SLOT_CRAFTS, button(Material.CRAFTING_TABLE, "config.crafts", "config.crafts_lore"));
        gui.setItem(SLOT_RELOAD, button(Material.RECOVERY_COMPASS, "config.reload", "config.reload_lore"));
        gui.setItem(SLOT_DEBUG, button(Material.COMMAND_BLOCK, "config.debug", "config.debug_lore"));
        player.openInventory(gui);
    }

    private ItemStack button(Material material, String nameKey, String loreKey) {
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.i18n.tr(nameKey).decoration(TextDecoration.ITALIC, false));
        meta.lore(plugin.i18n.trList(loreKey));
        item.setItemMeta(meta);
        return item;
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
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        switch (event.getSlot()) {
            case SLOT_KIT -> plugin.kitSelectorListener.openKitSelector(player);
            case SLOT_CRAFTS -> {
                plugin.craftLimiter.clearCrafts();
                player.sendMessage(plugin.i18n.tr("command.crafts_cleared"));
            }
            case SLOT_RELOAD -> {
                plugin.doReload();
                player.sendMessage(plugin.i18n.tr("command.reloaded"));
            }
            case SLOT_DEBUG -> {
                player.closeInventory();
                player.sendMessage(plugin.i18n.tr("command.debug_usage"));
            }
            default -> {
            }
        }
    }

    @EventHandler()
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().title().equals(title())) {
            event.setCancelled(true);
        }
    }
}
