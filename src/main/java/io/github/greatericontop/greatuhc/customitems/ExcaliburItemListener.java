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
import io.github.greatericontop.greatuhc.util.TrueDamageHelper;
import org.bukkit.Particle;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/*
 * Excalibur: hits explode for 5 true damage, 6 second cooldown.
 * Ported from WeaponMaster.
 */
public class ExcaliburItemListener implements Listener {
    private static final double DAMAGE = 5.0;
    private static final long COOLDOWN_TICKS = 120L;

    private final Map<UUID, Boolean> cooldowns = new HashMap<>();
    private final GreatUHCMain plugin;

    public ExcaliburItemListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager().getType() != EntityType.PLAYER)  return;
        Player player = (Player) event.getDamager();
        if (!ItemIdUtil.hasId(player.getInventory().getItemInMainHand(), "id: EXCALIBUR"))  return;
        if (!(event.getEntity() instanceof LivingEntity victim))  return;
        if (!cooldowns.getOrDefault(player.getUniqueId(), true))  return;

        new BukkitRunnable() {
            public void run() {
                if (victim.isDead()) {
                    cancel();
                    return;
                }
                victim.getWorld().createExplosion(victim.getLocation(), 0.0F);
                victim.getWorld().spawnParticle(Particle.EXPLOSION, victim.getLocation(), 4);
                TrueDamageHelper.dealTrueDamage(victim, DAMAGE, "uhc:excalibur"); // dealing true damage does NOT require no damage ticks
            }
        }.runTaskLater(plugin, 1L);
        cooldowns.put(player.getUniqueId(), false);
        new BukkitRunnable() {
            public void run() {
                cooldowns.put(player.getUniqueId(), true);
            }
        }.runTaskLater(plugin, COOLDOWN_TICKS);
    }

}
