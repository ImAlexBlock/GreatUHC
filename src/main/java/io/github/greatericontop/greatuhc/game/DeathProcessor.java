package io.github.greatericontop.greatuhc.game;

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
import io.github.greatericontop.greatuhc.mechanics.LootChestListener;
import io.github.greatericontop.greatuhc.modify.Modify;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Turns a death into a loot chest, plus the statistics and messaging around it.
 */
public class DeathProcessor {

    private final GreatUHCMain plugin;
    private final Random random = new Random();

    public DeathProcessor(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public void handlePlayerDeath(Player player, Player killer, EntityDamageEvent.DamageCause cause) {
        List<ItemStack> drops = buildDrops(player.getUniqueId(), player.getName(), player.getInventory().getContents());
        player.getInventory().clear();
        eliminate(player.getUniqueId(), player.getName(), drops, player.getLocation(), killer, causeText(cause));
    }

    public void handleBodyDeath(OfflineBody.Body body, Player killer, EntityDamageEvent.DamageCause cause) {
        eliminate(body.uuid, body.name, buildDrops(body.uuid, body.name, body.contents), body.location, killer, causeText(cause));
    }

    public void handleBodyExpiry(OfflineBody.Body body) {
        eliminate(body.uuid, body.name, buildDrops(body.uuid, body.name, body.contents), body.location, null,
                plugin.i18n.trText("death.cause.disconnect"));
    }

    /** Localized, plain-text summary of the damage cause shown on the loot chest hologram. */
    private String causeText(EntityDamageEvent.DamageCause cause) {
        if (cause == null) {
            return plugin.i18n.trText("death.cause.unknown");
        }
        String key = switch (cause) {
            case ENTITY_ATTACK, ENTITY_SWEEP_ATTACK -> "death.cause.entity_attack";
            case PROJECTILE -> "death.cause.projectile";
            case FALL -> "death.cause.fall";
            case FIRE -> "death.cause.fire";
            case FIRE_TICK -> "death.cause.fire_tick";
            case LAVA -> "death.cause.lava";
            case DROWNING -> "death.cause.drowning";
            case SUFFOCATION -> "death.cause.suffocation";
            case VOID -> "death.cause.void";
            case STARVATION -> "death.cause.starvation";
            case POISON -> "death.cause.poison";
            case MAGIC -> "death.cause.magic";
            case WITHER -> "death.cause.wither";
            case WORLD_BORDER -> "death.cause.world_border";
            case CONTACT -> "death.cause.contact";
            case CRAMMING -> "death.cause.cramming";
            case BLOCK_EXPLOSION -> "death.cause.block_explosion";
            case ENTITY_EXPLOSION -> "death.cause.entity_explosion";
            case LIGHTNING -> "death.cause.lightning";
            case FLY_INTO_WALL -> "death.cause.fly_into_wall";
            case HOT_FLOOR -> "death.cause.hot_floor";
            case FREEZE -> "death.cause.freeze";
            case SONIC_BOOM -> "death.cause.sonic_boom";
            case CAMPFIRE -> "death.cause.campfire";
            case DRAGON_BREATH -> "death.cause.dragon_breath";
            case FALLING_BLOCK -> "death.cause.falling_block";
            case THORNS -> "death.cause.thorns";
            case MELTING -> "death.cause.melting";
            default -> null;
        };
        if (key != null) {
            return plugin.i18n.trText(key);
        }
        String[] words = cause.name().toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder text = new StringBuilder();
        for (String word : words) {
            if (text.length() > 0) {
                text.append(' ');
            }
            text.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return text.toString();
    }

    private List<ItemStack> buildDrops(UUID victim, String name, ItemStack[] contents) {
        List<ItemStack> drops = new ArrayList<>();
        for (ItemStack stack : contents) {
            if (stack != null && !stack.getType().isAir()) {
                drops.add(stack);
            }
        }
        drops.add(new ItemStack(Material.GOLD_INGOT, 2 + random.nextInt(4)));
        ItemStack head = new ItemStack(Material.PLAYER_HEAD, plugin.uhcDoubleHeads ? 2 : 1);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(victim));
        meta.displayName(plugin.i18n.tr("item.player_head", name).decoration(TextDecoration.ITALIC, false)
                .append(Component.space())
                .append(plugin.i18n.tr("item.use_hint").decoration(TextDecoration.ITALIC, false)));
        meta.addEnchant(Enchantment.LUCK_OF_THE_SEA, 1, true);
        head.setItemMeta(meta);
        drops.add(head);
        return drops;
    }

    private void eliminate(UUID uuid, String name, List<ItemStack> drops, Location location, Player killer,
                           String causeText) {
        if (!plugin.gameManager.isParticipant(uuid)) {
            // Spectators and bypass players are not part of the match: no elimination, no statistics.
            for (ItemStack stack : drops) {
                location.getWorld().dropItemNaturally(location, stack);
            }
            return;
        }
        plugin.statsManager.recordDeath(uuid);
        if (killer != null && plugin.gameManager.isParticipant(killer.getUniqueId())) {
            plugin.statsManager.recordKill(killer.getUniqueId());
        }
        plugin.gameManager.eliminate(uuid);
        if (plugin.teamManager != null) {
            plugin.teamManager.onEliminated(uuid, name, location);
        }
        Bukkit.broadcast(plugin.i18n.tr("death.eliminated", name));
        if (killer != null) {
            killer.sendMessage(plugin.i18n.tr("death.killer", name));
            killer.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 100, 0));
        }
        boolean chestPlaced = plugin.gameManager.isActive(Modify.LOOT_CHEST)
                && plugin.lootChests.create(location, drops,
                        new LootChestListener.DeathInfo(name, causeText, killer == null ? null : killer.getName()));
        if (!chestPlaced) {
            for (ItemStack stack : drops) {
                location.getWorld().dropItemNaturally(location, stack);
            }
        }
        if (plugin.gameManager.isActive(Modify.DYNAMIC_BALANCE)) {
            plugin.ratingManager.applyHandicaps(Bukkit.getOnlinePlayers().toArray(new Player[0]));
        }
        plugin.gameManager.checkWinnerNow();
    }
}
