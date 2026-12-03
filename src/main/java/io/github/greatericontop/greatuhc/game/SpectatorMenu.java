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
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Spectators stay in the match world. Their own inventory holds one head per surviving player;
 * clicking a head teleports to that player.
 */
public class SpectatorMenu implements Listener {

    /** The return item keeps this hotbar slot, so heads never overwrite it. */
    private static final int RETURN_ITEM_SLOT = 8;
    private static final int LAST_SLOT = 35;

    private final GreatUHCMain plugin;
    private final NamespacedKey headKey;
    /** Where each spectator died, so the respawn puts them back there instead of the world spawn. */
    private final Map<UUID, org.bukkit.Location> deathLocations = new HashMap<>();

    public SpectatorMenu(GreatUHCMain plugin) {
        this.plugin = plugin;
        this.headKey = new NamespacedKey("uhc", "spectator_head");
    }

    private boolean isSpectating(Player player) {
        return player.getGameMode() == GameMode.SPECTATOR
                && plugin.gameManager.getCurrentPhase().isRunning();
    }

    /** Rebuilds one spectator's inventory: one head per surviving player, plus the return item. */
    public void refresh(Player player) {
        if (!isSpectating(player)) {
            return;
        }
        player.getInventory().clear();
        List<Player> alive = plugin.gameManager.getAlivePlayers();
        int slot = 0;
        for (Player target : alive) {
            while (slot == RETURN_ITEM_SLOT) {
                slot++;
            }
            if (slot > LAST_SLOT) {
                break;
            }
            player.getInventory().setItem(slot++, head(target));
        }
        if (alive.isEmpty()) {
            player.sendMessage(plugin.i18n.tr("spectator.no_survivors"));
        }
        plugin.gameManager.getLobbyManager().giveReturnItem(player);
    }

    /** Refreshes every spectator, so the heads follow who is still alive. */
    public void refreshAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            refresh(player);
        }
    }

    private ItemStack head(Player target) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD, 1);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(target);
        meta.displayName(plugin.i18n.tr("spectator.head", target.getName())
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(plugin.i18n.trList("spectator.head_lore"));
        meta.getPersistentDataContainer().set(headKey, PersistentDataType.STRING,
                target.getUniqueId().toString());
        head.setItemMeta(meta);
        return head;
    }

    @EventHandler()
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (!isSpectating(player)) {
            return;
        }
        // No world switch, no teleport: the spectator respawns where they died.
        org.bukkit.Location death = deathLocations.remove(player.getUniqueId());
        if (death != null) {
            event.setRespawnLocation(death);
        }
        Bukkit.getScheduler().runTask(plugin, () -> refresh(player));
    }

    @EventHandler()
    public void onDeath(PlayerDeathEvent event) {
        deathLocations.put(event.getEntity().getUniqueId(), event.getEntity().getLocation());
        // The heads of the other spectators must lose the player who just died.
        Bukkit.getScheduler().runTask(plugin, this::refreshAll);
    }

    @EventHandler()
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !isSpectating(player)) {
            return;
        }
        if (event.getView().getType() != InventoryType.CRAFTING) {
            return;
        }
        event.setCancelled(true);
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) {
            return;
        }
        String raw = clicked.getItemMeta() == null ? null
                : clicked.getItemMeta().getPersistentDataContainer().get(headKey, PersistentDataType.STRING);
        if (raw == null) {
            return;
        }
        UUID targetId;
        try {
            targetId = UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return;
        }
        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !plugin.gameManager.getAlivePlayers().contains(target)) {
            player.sendMessage(plugin.i18n.tr("spectator.target_gone"));
            refresh(player);
            return;
        }
        player.closeInventory();
        player.teleport(target.getLocation());
        player.sendMessage(plugin.i18n.tr("spectator.teleported", target.getName()));
    }

    @EventHandler()
    public void onDrop(PlayerDropItemEvent event) {
        if (isSpectating(event.getPlayer())) {
            event.setCancelled(true);
        }
    }
}
