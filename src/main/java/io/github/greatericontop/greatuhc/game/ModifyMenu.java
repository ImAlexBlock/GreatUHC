package io.github.greatericontop.greatuhc.game;

/*
 * Copyright (C) 2023-present greateric.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

import io.github.greatericontop.greatuhc.GreatUHCMain;
import io.github.greatericontop.greatuhc.modify.Modify;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Map;

/** Read-only preview of the default and random modify catalogue. */
public final class ModifyMenu implements Listener {
    private static final Map<Modify, Material> ICONS = Map.ofEntries(
            Map.entry(Modify.HOT_HANDS, Material.BLAZE_POWDER),
            Map.entry(Modify.BETTER_TOOLS, Material.DIAMOND_PICKAXE),
            Map.entry(Modify.LOOT_CHEST, Material.CHEST),
            Map.entry(Modify.NATURAL_TALENT, Material.EMERALD),
            Map.entry(Modify.DYNAMIC_BALANCE, Material.SCAFFOLDING),
            Map.entry(Modify.FOCUS_FIGHT, Material.IRON_SWORD),
            Map.entry(Modify.HUMID, Material.WATER_BUCKET),
            Map.entry(Modify.SHALLOWS, Material.KELP),
            Map.entry(Modify.LUMBERJACK, Material.IRON_AXE),
            Map.entry(Modify.TRIPLE_ORE, Material.DIAMOND_ORE),
            Map.entry(Modify.GOLDEN_LEAVES, Material.GOLDEN_APPLE),
            Map.entry(Modify.NO_FALL_DAMAGE, Material.FEATHER),
            Map.entry(Modify.NO_SHIELD, Material.SHIELD),
            Map.entry(Modify.ANCIENT_COMBAT, Material.STONE_SWORD),
            Map.entry(Modify.SILENCE_FIX, Material.NOTE_BLOCK),
            Map.entry(Modify.CRAZY_ENCHANT, Material.ENCHANTED_BOOK),
            Map.entry(Modify.NO_BOW, Material.BOW),
            Map.entry(Modify.UNBREAKABLE, Material.OBSIDIAN));

    private final GreatUHCMain plugin;
    public ModifyMenu(GreatUHCMain plugin) { this.plugin = plugin; }

    private Component title() { return plugin.i18n.tr("modify.menu.title"); }

    public void open(Player player) {
        Holder holder = new Holder();
        Inventory inventory = Bukkit.createInventory(holder, 54, title());
        holder.inventory = inventory;
        for (Modify modify : Modify.values()) {
            ItemStack item = new ItemStack(ICONS.getOrDefault(modify, Material.PAPER));
            ItemMeta meta = item.getItemMeta();
            meta.displayName(plugin.i18n.tr(modify.nameKey()));
            boolean forced = plugin.modifyManager.isForced(modify);
            boolean pooled = plugin.modifyManager.isRandomMode() && plugin.modifyManager.isPoolEnabled(modify);
            boolean enabled = forced || pooled;
            String kind = modify.kind() == Modify.Kind.DEFAULT ? "modify.menu.default" : "modify.menu.random";
            String status = enabled ? "modify.menu.enabled" : "modify.menu.disabled";
            List<Component> lore = new java.util.ArrayList<>();
            lore.add(plugin.i18n.tr(kind));
            lore.add(plugin.i18n.tr(status));
            lore.add(plugin.i18n.tr(modify.descriptionKey()));
            if (!forced && pooled) {
                lore.add(plugin.i18n.tr("modify.menu.chance", plugin.modifyManager.poolChance(modify) * 100.0));
            }
            meta.lore(lore);
            item.setItemMeta(meta);
            inventory.addItem(item);
        }
        player.openInventory(inventory);
    }

    @EventHandler()
    public void onClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    @EventHandler()
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    /** A stable owner lets the menu survive title changes from /uhc reload. */
    private static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
