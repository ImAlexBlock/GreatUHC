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
import io.github.greatericontop.greatuhc.game.pregame.KitSelectorGUIListener;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.logging.Level;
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
    private final NamespacedKey selectorItemKey;
    private final NamespacedKey modifiesItemKey;
    private final NamespacedKey teamItemKey;

    /** Hotbar slot of the team menu item. */
    private static final int TEAM_ITEM_SLOT = 7;

    public LobbyManager(GreatUHCMain plugin) {
        this.plugin = plugin;
        this.returnItemKey = new NamespacedKey("uhc", "return_item");
        this.selectorItemKey = new NamespacedKey("uhc", "kit_selector");
        this.modifiesItemKey = new NamespacedKey("uhc", "match_modifies");
        this.teamItemKey = new NamespacedKey("uhc", "team_menu");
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

    /** True while the player is in the lobby world outside a match. */
    public boolean isLobby(Player player) {
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        if (phase != GamePhase.WAITING && phase != GamePhase.COUNTDOWN) {
            return false;
        }
        return isLobbyWorld(player);
    }

    private boolean isLobbyWorld(Player player) {
        World world = lobbyWorld();
        return world != null && world.equals(player.getWorld());
    }

    /** Still waiting for the async spread; keep the lobby inert so nothing leaks into the match. */
    private boolean isPendingInLobby(Player player) {
        return plugin.gameManager.getCurrentPhase() == GamePhase.GRACE_PERIOD
                && plugin.gameManager.isPendingPlacement(player.getUniqueId())
                && isLobbyWorld(player);
    }

    /**
     * Builds the spawn platform and makes the lobby world safe. The world is flat, so without a
     * platform a player would fall from the configured spawn and die.
     */
    public void prepareLobby() {
        World world = lobbyWorld();
        if (world == null) {
            plugin.console(Level.WARNING, plugin.i18n.trText("console.lobby_world_missing"));
            return;
        }
        Location spawn = spawn();
        int centerX = spawn.getBlockX();
        int centerY = spawn.getBlockY();
        int centerZ = spawn.getBlockZ();

        // 9x9 bedrock floor, a 13x13 fence ring around it, and air above the floor.
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                boolean inside = Math.abs(dx) <= 4 && Math.abs(dz) <= 4;
                if (inside) {
                    world.getBlockAt(centerX + dx, centerY - 1, centerZ + dz).setType(Material.BEDROCK);
                    world.getBlockAt(centerX + dx, centerY, centerZ + dz).setType(Material.AIR);
                    world.getBlockAt(centerX + dx, centerY + 1, centerZ + dz).setType(Material.AIR);
                } else {
                    world.getBlockAt(centerX + dx, centerY, centerZ + dz).setType(Material.OAK_FENCE);
                }
            }
        }
        world.setSpawnLocation(spawn);

        // No mobs, no daylight or weather drift.
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        world.setGameRule(GameRule.SHOW_DEATH_MESSAGES, false);
        world.setGameRule(GameRule.LOCATOR_BAR, false);
        world.setDifficulty(Difficulty.PEACEFUL);
        world.setTime(6000L);
        world.setStorm(false);
        for (Entity entity : world.getEntities()) {
            if (entity instanceof Enemy) {
                entity.remove();
            }
        }
        plugin.console(Level.INFO, plugin.i18n.trText("console.lobby_platform_ready",
                spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ(), world.getName()));
    }

    @EventHandler()
    public void onLobbyFall(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (isPendingInLobby(player)) {
            event.setCancelled(true);
            return;
        }
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) {
            return;
        }
        if (isLobby(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLobbyPvp(EntityDamageByEntityEvent event) {
        GamePhase phase = plugin.gameManager.getCurrentPhase();
        if (phase != GamePhase.WAITING && phase != GamePhase.COUNTDOWN) {
            return;
        }
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player attacker = attackerOf(event.getDamager());
        if (attacker != null) {
            event.setCancelled(true);
        }
    }

    private static Player attackerOf(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    @EventHandler()
    public void onLobbyRespawn(PlayerRespawnEvent event) {
        if (!isLobby(event.getPlayer())) {
            return;
        }
        Location spawn = spawn();
        if (spawn != null) {
            event.setRespawnLocation(spawn);
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = event.getPlayer();
            if (player.isOnline() && isLobby(player)) {
                sendToLobby(player);
            }
        });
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
        player.getInventory().setItem(0, KitSelectorGUIListener.buildSelectorItem(plugin));
        player.getInventory().setItem(4, buildModifiesItem());
        giveTeamItem(player);
        giveReturnItem(player);
    }

    /** The team menu item exists only while team mode is on and the player is in the lobby. */
    public boolean isTeamItem(ItemStack stack) {
        return hasByte(stack, teamItemKey);
    }

    private ItemStack buildTeamItem() {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.i18n.itemName("team.menu.item", "team.menu.item_hint"));
        meta.getPersistentDataContainer().set(teamItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private void giveTeamItem(Player player) {
        if (plugin.teamManager == null || !plugin.teamManager.isTeamMode()) {
            return;
        }
        if (isTeamItem(player.getInventory().getItem(TEAM_ITEM_SLOT))) {
            return;
        }
        if (!isEmptySlot(player, TEAM_ITEM_SLOT)) {
            return;
        }
        player.getInventory().setItem(TEAM_ITEM_SLOT, buildTeamItem());
    }

    /**
     * Adds or removes the team item for every lobby player, so a mode change or a reload takes effect at once.
     * A player who already moved the item keeps it.
     */
    public void refreshTeamItems() {
        boolean enabled = plugin.teamManager != null && plugin.teamManager.isTeamMode();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!isLobby(player)) {
                continue;
            }
            if (enabled) {
                giveTeamItem(player);
                continue;
            }
            for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
                if (isTeamItem(player.getInventory().getItem(slot))) {
                    player.getInventory().setItem(slot, null);
                }
            }
        }
    }

    private double maxHealth(Player player) {
        var attribute = player.getAttribute(Attribute.MAX_HEALTH);
        return attribute == null ? 20.0 : attribute.getValue();
    }

    public boolean isReturnItem(ItemStack stack) {
        return hasByte(stack, returnItemKey);
    }
    public boolean isModifiesItem(ItemStack stack) {
        return hasByte(stack, modifiesItemKey);
    }

    private ItemStack buildModifiesItem() {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.i18n.tr("modify.menu.item"));
        meta.getPersistentDataContainer().set(modifiesItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    /** The kit selector is given in slot 0, so it needs the same drop and swap protection. */
    public boolean isSelectorItem(ItemStack stack) {
        return hasByte(stack, selectorItemKey);
    }

    private boolean isProtectedItem(ItemStack stack) {
        return isReturnItem(stack) || isSelectorItem(stack) || isModifiesItem(stack) || isTeamItem(stack);
    }

    private boolean hasByte(ItemStack stack, NamespacedKey key) {
        if (stack == null || stack.getType().isAir()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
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
        if (!isEmptySlot(player, slot)) {
            slot = -1;
            for (int i = 0; i < 9; i++) {
                if (isEmptySlot(player, i)) {
                    slot = i;
                    break;
                }
            }
            if (slot < 0) {
                slot = 8;
            }
        }
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.i18n.itemName("lobby.return_item", "lobby.return_hint"));
        meta.getPersistentDataContainer().set(returnItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        player.getInventory().setItem(slot, item);
    }

    /** Paper returns null for an empty inventory slot; only air/null mean free. */
    private boolean isEmptySlot(Player player, int slot) {
        ItemStack stack = player.getInventory().getItem(slot);
        return stack == null || stack.getType().isAir();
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
            plugin.console(Level.WARNING, plugin.i18n.trText("console.plugin_message_failed", e.getMessage()));
            return;
        }
        player.sendPluginMessage(plugin, BUNGEE_CHANNEL, buffer.toByteArray());
    }

    @EventHandler()
    public void onInteract(PlayerInteractEvent event) {
        if (isPendingInLobby(event.getPlayer())) {
            event.setCancelled(true);
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack held = event.getItem();
        if (isModifiesItem(held)) {
            event.setCancelled(true);
            plugin.modifyMenu.open(event.getPlayer());
            return;
        }
        if (isTeamItem(held)) {
            event.setCancelled(true);
            if (!plugin.teamManager.isTeamMode()) {
                event.getPlayer().sendMessage(plugin.i18n.tr("team.menu.disabled"));
                return;
            }
            plugin.teamMenu.open(event.getPlayer());
            return;
        }
        if (isReturnItem(held)) {
            event.setCancelled(true);
            sendToTargetServer(event.getPlayer());
        }
    }

    @EventHandler()
    public void onDrop(PlayerDropItemEvent event) {
        if (isPendingInLobby(event.getPlayer()) || isProtectedItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler()
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (isProtectedItem(event.getMainHandItem()) || isProtectedItem(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    /** A lobby death must not leak the menu items into the world. */
    @EventHandler()
    public void onLobbyDeath(PlayerDeathEvent event) {
        if (!isLobby(event.getPlayer())) {
            return;
        }
        event.getDrops().removeIf(this::isProtectedItem);
    }

    @EventHandler()
    public void onClick(InventoryClickEvent event) {
        if (isProtectedItem(event.getCurrentItem()) || isProtectedItem(event.getCursor())) {
            event.setCancelled(true);
            return;
        }
        // A hotbar swap moves the item without touching the cursor or the clicked slot.
        if (event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0
                && isProtectedItem(event.getWhoClicked().getInventory().getItem(event.getHotbarButton()))) {
            event.setCancelled(true);
            return;
        }
        if (event.getClick() == ClickType.SWAP_OFFHAND
                && isProtectedItem(event.getWhoClicked().getInventory().getItemInOffHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler()
    public void onDrag(InventoryDragEvent event) {
        if (isProtectedItem(event.getOldCursor())) {
            event.setCancelled(true);
        }
    }
}
