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

import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/*
 * Assassin's Blade: hits from behind deal 40% more damage.
 * Ported from WeaponMaster.
 */
public class AssassinsBladeListener implements Listener {
    private static final float REQUIRED_ANGLE = 40.0F;
    private static final double DAMAGE_MULTIPLIER = 1.4;

    @EventHandler(ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager().getType() != EntityType.PLAYER)  return;
        Player player = (Player) event.getDamager();
        if (!ItemIdUtil.hasId(player.getInventory().getItemInMainHand(), "id: ASSASSINS_BLADE"))  return;
        Entity target = event.getEntity();

        // If attacker and target face the same direction, the attacker is behind the target.
        float playerYaw = (player.getLocation().getYaw() + 360) % 360;
        float targetYaw = (target.getLocation().getYaw() + 360) % 360;
        float angle = Math.abs(playerYaw - targetYaw); // 0 ~ 360
        if (angle < REQUIRED_ANGLE || 360-REQUIRED_ANGLE < angle) {
            event.setDamage(event.getDamage() * DAMAGE_MULTIPLIER);
            player.getWorld().spawnParticle(Particle.LARGE_SMOKE, target.getLocation(), 40);
        }
    }

}
