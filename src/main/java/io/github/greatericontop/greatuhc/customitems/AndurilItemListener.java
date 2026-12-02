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
 * Anduril: permanent Speed I and Resistance I while held.
 * Ported from WeaponMaster.
 */
public class AndurilItemListener implements Listener {
    private static final int EFFECT_TICKS = 39;
    private static final long EFFECT_EVERY = 5L;

    private final GreatUHCMain plugin;
    public AndurilItemListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public void registerRunnable() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (!ItemIdUtil.hasId(player.getInventory().getItemInMainHand(), "id: ANDURIL"))  continue;
                    player.addPotionEffect(new PotionEffect(PotionEffectType.DAMAGE_RESISTANCE, EFFECT_TICKS, 0, true));
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, EFFECT_TICKS, 0, true));
                }
            }
        }.runTaskTimer(plugin, 200L, EFFECT_EVERY);
    }

}
