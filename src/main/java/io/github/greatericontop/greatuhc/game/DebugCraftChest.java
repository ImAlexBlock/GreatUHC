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
import io.github.greatericontop.greatuhc.customitems.Crafts;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /uhc debug crafts}: a chest GUI listing every registered craft result, for handing them out.
 */
public class DebugCraftChest implements Listener {

    private static final int PAGE_SIZE = 45;
    private static final int SLOT_PREVIOUS = 45;
    private static final int SLOT_NEXT = 49;

    private final GreatUHCMain plugin;
    private final Map<UUID, Integer> pages = new HashMap<>();

    public DebugCraftChest(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private Component title() {
        return plugin.i18n.tr("debug.crafts_title");
    }

    /** Opens page 0. Returns false when the craft registry is not filled yet. */
    public boolean open(Player player) {
        List<ItemStack> results = Crafts.allResults();
        if (results.isEmpty()) {
            return false;
        }
        show(player, results, 0);
        return true;
    }

    private void show(Player player, List<ItemStack> results, int page) {
        int pageCount = Math.max(1, (results.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.max(0, Math.min(pageCount - 1, page));
        Inventory gui = Bukkit.createInventory(player, 54, title());
        int start = current * PAGE_SIZE;
        for (int slot = 0; slot < PAGE_SIZE && start + slot < results.size(); slot++) {
            gui.setItem(slot, results.get(start + slot).clone());
        }
        if (current > 0) {
            gui.setItem(SLOT_PREVIOUS, arrow("debug.crafts_prev"));
        }
        if (current + 1 < pageCount) {
            gui.setItem(SLOT_NEXT, arrow("debug.crafts_next"));
        }
        pages.put(player.getUniqueId(), current);
        player.openInventory(gui);
    }

    private ItemStack arrow(String key) {
        ItemStack item = new ItemStack(Material.ARROW, 1);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.i18n.tr(key));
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
        int slot = event.getSlot();
        int page = pages.getOrDefault(player.getUniqueId(), 0);
        List<ItemStack> results = Crafts.allResults();
        if (results.isEmpty()) {
            return;
        }
        if (slot == SLOT_NEXT) {
            show(player, results, page + 1);
            return;
        }
        if (slot == SLOT_PREVIOUS) {
            show(player, results, page - 1);
            return;
        }
        if (slot < 0 || slot >= PAGE_SIZE) {
            return;
        }
        int index = page * PAGE_SIZE + slot;
        if (index >= results.size()) {
            return;
        }
        ItemStack result = results.get(index).clone();
        for (ItemStack leftover : player.getInventory().addItem(result).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }

    @EventHandler()
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().title().equals(title())) {
            event.setCancelled(true);
        }
    }

    @EventHandler()
    public void onQuit(PlayerQuitEvent event) {
        pages.remove(event.getPlayer().getUniqueId());
    }
}
