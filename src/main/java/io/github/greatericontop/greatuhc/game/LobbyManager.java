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
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * Lobby spawn, lobby inventory and the "return to lobby server" item.
 */
public class LobbyManager implements Listener {

    public static final String BUNGEE_CHANNEL = "BungeeCord";

    private final GreatUHCMain plugin;
    private final NamespacedKey returnItemKey;

    public LobbyManager(GreatUHCMain plugin) {
        this.plugin = plugin;
        this.returnItemKey = new NamespacedKey("uhc", "return_item");
    }

    public void registerChannel() {
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, BUNGEE_CHANNEL);
    }

    public World lobbyWorld() {
        String name = plugin.getConfig().getString("lobby.world", "world");
        World world = name == null ? null : Bukkit.getWorld(name);
        if (world == null) {
            List<World> worlds = Bukkit.getWorlds();
            world = worlds.isEmpty() ? null : worlds.get(0);
        }
        return world;
    }

    public Location spawn() {
        World world = lobbyWorld();
        if (world == null) {
            return null;
        }
        List<Double> spawn = plugin.getConfig().getDoubleList("lobby.spawn");
        if (spawn.size() < 3) {
            return world.getSpawnLocation();
        }
        return new Location(world, spawn.get(0), spawn.get(1), spawn.get(2));
    }

    /** Puts the player in the lobby, in adventure mode, with the return item. */
    public void sendToLobby(Player player) {
        Location spawn = spawn();
        if (spawn != null) {
            player.teleport(spawn);
        }
        player.setGameMode(GameMode.ADVENTURE);
        player.getInventory().clear();
        player.getAttribute(Attribute.MAX_HEALTH).setBaseValue(20.0);
        player.setHealth(maxHealth(player));
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        player.setFireTicks(0);
        player.setLevel(0);
        player.setExp(0.0F);
        for (var effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        giveReturnItem(player);
    }

    private double maxHealth(Player player) {
        var attribute = player.getAttribute(Attribute.MAX_HEALTH);
        return attribute == null ? 20.0 : attribute.getValue();
    }

    public boolean isReturnItem(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(returnItemKey, PersistentDataType.BYTE);
    }

    public void giveReturnItem(Player player) {
        if (!plugin.getConfig().getBoolean("lobby.return_item.enabled", true)) {
            return;
        }
        Material material;
        try {
            material = Material.valueOf(plugin.getConfig().getString("lobby.return_item.material", "COMPASS"));
        } catch (IllegalArgumentException e) {
            material = Material.COMPASS;
        }
        int slot = Math.max(0, Math.min(8, plugin.getConfig().getInt("lobby.return_item.slot", 8)));
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.i18n.tr("lobby.return_item"));
        meta.lore(List.of(plugin.i18n.tr("lobby.return_item_lore")));
        meta.getPersistentDataContainer().set(returnItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        player.getInventory().setItem(slot, item);
    }

    private void sendToTargetServer(Player player) {
        String target = plugin.getConfig().getString("lobby.return_item.target_server", "lobby");
        if (target == null || target.isEmpty()) {
            return;
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeUTF("Connect");
            out.writeUTF(target);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not build the BungeeCord plugin message: " + e.getMessage());
            return;
        }
        player.sendPluginMessage(plugin, BUNGEE_CHANNEL, buffer.toByteArray());
    }

    @EventHandler()
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!isReturnItem(event.getPlayer().getInventory().getItemInMainHand())) {
            return;
        }
        event.setCancelled(true);
        sendToTargetServer(event.getPlayer());
    }

    @EventHandler()
    public void onDrop(PlayerDropItemEvent event) {
        if (isReturnItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler()
    public void onClick(InventoryClickEvent event) {
        if (isReturnItem(event.getCurrentItem()) || isReturnItem(event.getCursor())) {
            event.setCancelled(true);
            return;
        }
        // A hotbar swap moves the item without touching the cursor or the clicked slot.
        if (event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0
                && isReturnItem(event.getWhoClicked().getInventory().getItem(event.getHotbarButton()))) {
            event.setCancelled(true);
            return;
        }
        if (event.getClick() == ClickType.SWAP_OFFHAND
                && isReturnItem(event.getWhoClicked().getInventory().getItemInOffHand())) {
            event.setCancelled(true);
        }
    }
}
