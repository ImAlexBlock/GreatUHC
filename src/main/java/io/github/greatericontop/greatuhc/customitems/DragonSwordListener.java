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
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/*
 * Dragon Sword: 50% chance to deal up to 80% more damage (triangular distribution).
 * A full Dragon Armor set multiplies the bonus by 1.25.
 * Ported from WeaponMaster. WeaponMaster's upgrade path is not migrated because
 * GreatUHC has no Dragon Scale item.
 */
public class DragonSwordListener implements Listener {

    private final GreatUHCMain plugin;

    public DragonSwordListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    // triangular distribution parameters: minimum, maximum, mode
    private static final double A = 0.0;
    private static final double B = 0.8;
    private static final double C = 0.25;
    private static final double DRAGON_ARMOR_BUFF = 1.25;
    private static final double TRIGGER_PROBABILITY = 0.5;

    private double triangular(double random) {
        double F = (C - A) / (B - A);
        if (random < F) {
            return A + Math.sqrt(random * (B - A) * (C - A));
        } else {
            return B - Math.sqrt((1-random) * (B - A) * (B - C));
        }
    }

    private boolean hasFullDragonArmor(Player player) {
        return ItemIdUtil.hasId(player.getInventory().getHelmet(), "id: DRAGON_ARMOR")
                && ItemIdUtil.hasId(player.getInventory().getChestplate(), "id: DRAGON_ARMOR")
                && ItemIdUtil.hasId(player.getInventory().getLeggings(), "id: DRAGON_ARMOR")
                && ItemIdUtil.hasId(player.getInventory().getBoots(), "id: DRAGON_ARMOR");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true) // runs near the end to stack bonuses
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager().getType() != EntityType.PLAYER)  return;
        Player player = (Player) event.getDamager();
        if (!ItemIdUtil.hasId(player.getInventory().getItemInMainHand(), "id: DRAGON_SWORD"))  return;

        if (Math.random() < TRIGGER_PROBABILITY) {
            double multiplier = 1.0 + triangular(Math.random());
            if (hasFullDragonArmor(player)) {
                multiplier *= DRAGON_ARMOR_BUFF;
            }
            event.setDamage(event.getDamage() * multiplier);
            player.sendActionBar(plugin.i18n.tr("item.dragon_sword.hit",
                    String.format("%.1f", (multiplier - 1) * 100), String.format("%.1f", event.getDamage())));
        }
    }

}
