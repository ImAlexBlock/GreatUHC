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

import net.kyori.adventure.text.Component;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/*
 * Dragon Armor: each piece reduces damage taken by 5% and increases damage dealt by 2%.
 * A full set also scales with Protection levels and reduces hunger exhaustion.
 * Ported from WeaponMaster. WeaponMaster's upgrade path is not migrated because
 * GreatUHC has no Dragon Scale item.
 */
public class DragonArmorListener implements Listener {
    private static final double PROTECTION_EACH = 0.05;
    private static final double PROTECTION_ENCHANT = 0.0075;
    private static final double ATTACK_BONUS_EACH = 0.02;
    private static final float REDUCTION_HUNGER = 2.0F / 3.0F;
    private static final double MIN_DAMAGE_MULTIPLIER = 0.02;

    private static boolean isDragonArmor(ItemStack item) {
        return ItemIdUtil.hasId(item, "id: DRAGON_ARMOR");
    }

    private static boolean hasFullSet(PlayerInventory inventory) {
        return isDragonArmor(inventory.getHelmet())
                && isDragonArmor(inventory.getChestplate())
                && isDragonArmor(inventory.getLeggings())
                && isDragonArmor(inventory.getBoots());
    }

    @EventHandler(priority = EventPriority.LOW) // runs near the beginning
    public void onDamage(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID)  return;
        if (event.getEntity().getType() != EntityType.PLAYER)  return;
        Player player = (Player) event.getEntity();
        PlayerInventory inventory = player.getInventory();

        double damageProtection = 1.0;
        if (isDragonArmor(inventory.getHelmet()))  damageProtection -= PROTECTION_EACH;
        if (isDragonArmor(inventory.getChestplate()))  damageProtection -= PROTECTION_EACH;
        if (isDragonArmor(inventory.getLeggings()))  damageProtection -= PROTECTION_EACH;
        if (isDragonArmor(inventory.getBoots()))  damageProtection -= PROTECTION_EACH;
        if (hasFullSet(inventory)) {
            int a = inventory.getHelmet().getEnchantmentLevel(Enchantment.PROTECTION_ENVIRONMENTAL);
            int b = inventory.getChestplate().getEnchantmentLevel(Enchantment.PROTECTION_ENVIRONMENTAL);
            int c = inventory.getLeggings().getEnchantmentLevel(Enchantment.PROTECTION_ENVIRONMENTAL);
            int d = inventory.getBoots().getEnchantmentLevel(Enchantment.PROTECTION_ENVIRONMENTAL);
            damageProtection -= (a + b + c + d) * PROTECTION_ENCHANT;
        }
        if (damageProtection >= 0.999)  return;
        damageProtection = Math.max(damageProtection, MIN_DAMAGE_MULTIPLIER);

        event.setDamage(event.getDamage() * damageProtection);
        player.sendActionBar(Component.text(String.format("§eDamage was reduced by %.0f%% to %.1f.", 100*(1-damageProtection), event.getDamage())));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDamageFromEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager().getType() != EntityType.PLAYER)  return;
        Player player = (Player) event.getDamager();
        PlayerInventory inventory = player.getInventory();

        double damageBonus = 1.0;
        if (isDragonArmor(inventory.getHelmet()))  damageBonus += ATTACK_BONUS_EACH;
        if (isDragonArmor(inventory.getChestplate()))  damageBonus += ATTACK_BONUS_EACH;
        if (isDragonArmor(inventory.getLeggings()))  damageBonus += ATTACK_BONUS_EACH;
        if (isDragonArmor(inventory.getBoots()))  damageBonus += ATTACK_BONUS_EACH;
        if (damageBonus <= 1.001)  return;

        event.setDamage(event.getDamage() * damageBonus);
    }

    @EventHandler(priority = EventPriority.HIGH) // runs near the end
    public void onExhaustion(EntityExhaustionEvent event) {
        Player player = (Player) event.getEntity();
        if (!hasFullSet(player.getInventory()))  return;
        event.setExhaustion(event.getExhaustion() * REDUCTION_HUNGER);
    }

}
