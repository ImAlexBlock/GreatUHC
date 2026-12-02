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
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

/*
 * Warlock Pants: permanent Strength I while worn.
 * Ported from WeaponMaster.
 */
public class WarlockItemListener implements Listener {
    private static final int EFFECT_TICKS = 119;
    private static final long EFFECT_EVERY = 100L;

    private final GreatUHCMain plugin;
    public WarlockItemListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public void registerRunnable() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (!ItemIdUtil.hasId(player.getInventory().getLeggings(), "id: WARLOCK_PANTS"))  continue;
                    player.addPotionEffect(new PotionEffect(PotionEffectType.INCREASE_DAMAGE, EFFECT_TICKS, 0, true));
                }
            }
        }.runTaskTimer(plugin, 100L, EFFECT_EVERY);
    }

}
