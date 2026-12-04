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
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A zombie that stands in for a participant who disconnected. Reconnecting inside the window restores the player;
 * otherwise the body counts as a death.
 */
public class OfflineBody implements Listener {

    /** Saved state of a disconnected participant. */
    public static final class Body {
        public UUID uuid;
        public String name;
        public Zombie zombie;
        public Location location;
        public ItemStack[] contents = new ItemStack[0];
        public double health;
        public int expiryTick;
        public int restoredHealth;
    }

    private final GreatUHCMain plugin;
    private final GameManager gameManager;
    private final NamespacedKey bodyKey;
    private final Map<UUID, Body> bodies = new HashMap<>();
    private int clock;

    public OfflineBody(GreatUHCMain plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.bodyKey = new NamespacedKey("uhc", "offline_body");
    }

    public int reconnectTicks() {
        return Math.max(1, plugin.getConfig().getInt("disconnect.reconnect_seconds", 120)) * 20;
    }

    /** Called from {@code PlayerQuitEvent}; the player object is still valid here. */
    public void onQuit(Player player) {
        GamePhase phase = gameManager.getCurrentPhase();
        if (!phase.isMatch()) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (!gameManager.isParticipant(uuid) || gameManager.isEliminated(uuid)) {
            return;
        }
        // Still waiting for the first placement: no body, so a reconnect is routed into the match.
        if (gameManager.isPendingPlacement(uuid)) {
            return;
        }
        Location location = player.getLocation().clone();
        Zombie zombie = location.getWorld().spawn(location, Zombie.class, spawned -> {
            spawned.customName(Component.text(player.getName()));
            spawned.setCustomNameVisible(true);
            spawned.setPersistent(true);
            spawned.setRemoveWhenFarAway(false);
            spawned.setCanPickupItems(false);
            spawned.setSilent(true);
            spawned.setShouldBurnInDay(false);
            var equipment = spawned.getEquipment();
            if (equipment != null) {
                equipment.setArmorContents(player.getInventory().getArmorContents());
                equipment.setItemInMainHand(player.getInventory().getItemInMainHand());
                equipment.setItemInOffHand(player.getInventory().getItemInOffHand());
                for (var slot : org.bukkit.inventory.EquipmentSlot.values()) {
                    equipment.setDropChance(slot, 0.0F);
                }
            }
            var maxHealth = spawned.getAttribute(Attribute.MAX_HEALTH);
            var playerMax = player.getAttribute(Attribute.MAX_HEALTH);
            double max = playerMax == null ? 20.0 : playerMax.getValue();
            if (maxHealth != null) {
                maxHealth.setBaseValue(max);
            }
            spawned.setHealth(Math.max(1.0, Math.min(player.getHealth(), max)));
            spawned.getPersistentDataContainer().set(bodyKey, PersistentDataType.STRING, uuid.toString());
        });

        Body body = new Body();
        body.uuid = uuid;
        body.name = player.getName();
        body.zombie = zombie;
        body.location = location;
        body.contents = player.getInventory().getContents().clone();
        body.health = zombie.getHealth();
        body.expiryTick = clock + reconnectTicks();
        bodies.put(uuid, body);

        broadcast("disconnect.body", player.getName());
    }

    private void broadcast(String key, String player) {
        Bukkit.broadcast(plugin.i18n.tr(key, player));
    }

    public Body get(UUID uuid) {
        return bodies.get(uuid);
    }

    /** Called when the body dies to a player or a mob. */
    @EventHandler()
    public void onBodyDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Zombie zombie)) {
            return;
        }
        String raw = zombie.getPersistentDataContainer().get(bodyKey, PersistentDataType.STRING);
        if (raw == null) {
            return;
        }
        event.setDroppedExp(0);
        event.getDrops().clear();
        Body body = bodies.get(UUID.fromString(raw));
        if (body == null) {
            return;
        }
        bodies.remove(body.uuid);
        var lastDamage = zombie.getLastDamageCause();
        plugin.deathProcessor.handleBodyDeath(body, zombie.getKiller(),
                lastDamage == null ? null : lastDamage.getCause());
    }

    /** Removes the body and restores the player. Returns false when there is no body to restore. */
    public boolean restore(Player player) {
        Body body = bodies.remove(player.getUniqueId());
        if (body == null) {
            return false;
        }
        double health = body.health;
        if (body.zombie != null && !body.zombie.isDead()) {
            // Damage taken by the body while the player was offline counts.
            health = body.zombie.getHealth();
            body.zombie.remove();
        }
        player.teleport(body.location);
        var attribute = player.getAttribute(Attribute.MAX_HEALTH);
        double max = attribute == null ? 20.0 : attribute.getValue();
        player.setHealth(Math.max(1.0, Math.min(health, max)));
        return true;
    }

    /** Expires bodies whose window ran out. Called every tick from the game clock. */
    public void tick() {
        clock++;
        if (bodies.isEmpty()) {
            return;
        }
        List<Body> expired = new ArrayList<>();
        for (Body body : bodies.values()) {
            if (clock >= body.expiryTick) {
                expired.add(body);
            }
        }
        for (Body body : expired) {
            bodies.remove(body.uuid);
            if (body.zombie != null && !body.zombie.isDead()) {
                body.zombie.remove();
            }
            plugin.deathProcessor.handleBodyExpiry(body);
        }
    }

    public void clearAll() {
        for (Body body : bodies.values()) {
            if (body.zombie != null && !body.zombie.isDead()) {
                body.zombie.remove();
            }
        }
        bodies.clear();
    }
}
