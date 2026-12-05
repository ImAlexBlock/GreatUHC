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
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/*
 * Scorpion Bow: fully charged shots poison the target for 6 seconds.
 * Ported from WeaponMaster.
 */
public class ScorpionItemListener implements Listener {

    private final GreatUHCMain plugin;

    public ScorpionItemListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }
    private static final int DURATION = 120;
    private static final int AMPLIFIER = 0;

    private final Set<UUID> arrows = new HashSet<>();

    @EventHandler()
    public void onBowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player))  return;
        if (!ItemIdUtil.hasId(event.getBow(), "id: SCORPION_BOW"))  return;
        if (event.getForce() < 0.99) { // only allow fully charged shots
            player.sendMessage(plugin.i18n.trPlain("item.scorpion_bow.uncharged"));
            return;
        }
        arrows.add(event.getProjectile().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onArrowHit(EntityDamageByEntityEvent event) {
        if (!arrows.contains(event.getDamager().getUniqueId()))  return;
        if (event.getEntity() instanceof LivingEntity target) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.POISON, DURATION, AMPLIFIER));
        }
        arrows.remove(event.getDamager().getUniqueId());
    }

}
