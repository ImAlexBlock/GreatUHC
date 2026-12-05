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
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/*
 * Death's Scythe: each hit deals 30% of the target's health as true damage,
 * grants Strength based on the damage dealt, and costs durability.
 * Ported from WeaponMaster.
 */
public class DeathScytheItemListener implements Listener {
    private static final double DAMAGE_RATIO = 0.3;
    private static final int DURABILITY_THRESHOLD = 249; // iron hoe max durability - 1
    private static final long COOLDOWN_TICKS = 10L;

    private final Map<UUID, Boolean> cooldowns = new HashMap<>();
    private final GreatUHCMain plugin;

    public DeathScytheItemListener(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    private int getStrengthLevel(double damageAmount) {
        if (damageAmount >= 16.0)  return 4; // Strength V
        if (damageAmount >= 11.0)  return 3;
        if (damageAmount >= 7.0)  return 2;
        if (damageAmount >= 3.0)  return 1;
        return 0;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager().getType() != EntityType.PLAYER)  return;
        Player player = (Player) event.getDamager();
        if (!ItemIdUtil.hasId(player.getInventory().getItemInMainHand(), "id: DEATH_SCYTHE"))  return;
        if (!cooldowns.getOrDefault(player.getUniqueId(), true))  return;
        if (!(event.getEntity() instanceof LivingEntity target))  return;

        ItemStack scythe = player.getInventory().getItemInMainHand();
        if (!(scythe.getItemMeta() instanceof Damageable iMeta))  return;
        if (iMeta.getDamage() >= DURABILITY_THRESHOLD) { // 1 durability
            player.sendMessage(plugin.i18n.trPlain("item.death_s_scythe.no_durability"));
            return;
        }
        cooldowns.put(player.getUniqueId(), false);
        iMeta.setDamage(Math.min(iMeta.getDamage() + 26, DURABILITY_THRESHOLD));
        scythe.setItemMeta(iMeta);

        double damageAmount = (target.getHealth() + target.getAbsorptionAmount()) * DAMAGE_RATIO;
        TrueDamageHelper.dealTrueDamage(target, damageAmount, "uhc:scythe");
        int strengthLevel = getStrengthLevel(damageAmount);
        player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 300, strengthLevel, true));
        player.sendMessage(String.format("§3Dealt §4%.1f §3damage. You gained §bStrength §c%d§3 for §b15 §3seconds.", damageAmount, strengthLevel+1));

        if (COOLDOWN_TICKS > 0) {
            new BukkitRunnable() {
                public void run() {
                    cooldowns.put(player.getUniqueId(), true);
                }
            }.runTaskLater(plugin, COOLDOWN_TICKS);
        } else {
            cooldowns.put(player.getUniqueId(), true);
        }
    }

    /*
     * Prevent repairs
     */
    @EventHandler()
    public void onMending(PlayerItemMendEvent event) {
        if (ItemIdUtil.hasId(event.getItem(), "id: DEATH_SCYTHE")) {
            event.getPlayer().sendMessage(plugin.i18n.trPlain("item.death_s_scythe.no_mend"));
            event.setCancelled(true);
        }
    }

    @EventHandler()
    public void onAnvil(PrepareAnvilEvent event) {
        ItemStack scythe = event.getInventory().getItem(0);
        ItemStack sacrificeItem = event.getInventory().getItem(1);
        if (!ItemIdUtil.hasId(scythe, "id: DEATH_SCYTHE"))  return;
        if (sacrificeItem == null)  return;
        event.setResult(null);
        if (!event.getViewers().isEmpty()) {
            event.getViewers().get(0).sendMessage(plugin.i18n.trPlain("item.death_s_scythe.no_anvil"));
        }
    }

}
