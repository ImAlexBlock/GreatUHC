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
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/*
 * Exodus: regeneration on every hit, 4 second cooldown.
 * Ported from WeaponMaster.
 */
public class ExodusItemListener implements Listener {
    private static final long COOLDOWN_TICKS = 80L;

    private final Map<UUID, Boolean> cooldowns = new HashMap<>();
    private final GreatUHCMain plugin;

    public ExodusItemListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private void doExodusHeal(Player player) {
        if (!cooldowns.getOrDefault(player.getUniqueId(), true))  return;
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 1, true));
        cooldowns.put(player.getUniqueId(), false);
        new BukkitRunnable() {
            public void run() {
                cooldowns.put(player.getUniqueId(), true);
            }
        }.runTaskLater(plugin, COOLDOWN_TICKS);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamageByEntityPlayer(EntityDamageByEntityEvent event) {
        if (event.getDamager().getType() != EntityType.PLAYER)  return;
        Player player = (Player) event.getDamager();
        if (!ItemIdUtil.hasId(player.getInventory().getHelmet(), "id: EXODUS"))  return;
        doExodusHeal(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamageByEntityProjectile(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Projectile projectile))  return;
        if (!(projectile.getShooter() instanceof Player player))  return;
        if (!ItemIdUtil.hasId(player.getInventory().getHelmet(), "id: EXODUS"))  return;
        doExodusHeal(player);
    }

}
