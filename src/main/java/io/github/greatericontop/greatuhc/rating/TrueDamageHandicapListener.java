package io.github.greatericontop.greatuhc.rating;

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

import io.github.greatericontop.greatuhc.util.TrueDamageEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/*
 * Applies rating damage handicaps to item true damage.
 * Same behaviour as the old WeaponMaster event integration:
 * Excalibur and Ares are scaled, Death's Scythe is not.
 */
public class TrueDamageHandicapListener implements Listener {

    private final RatingManager ratingManager;
    public TrueDamageHandicapListener(RatingManager ratingManager) {
        this.ratingManager = ratingManager;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTrueDamage(TrueDamageEvent event) {
        if (!(event.getTarget() instanceof Player victim))  return;
        if (event.getCause().equals("uhc:scythe")) {
            // Do not change Death's Scythe damage
            return;
        }
        double damageFactor = ratingManager.handicaps.getOrDefault(victim.getUniqueId(), 1.0);
        event.setAmount(event.getAmount() * damageFactor);
    }

}
