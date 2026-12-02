package io.github.greatericontop.greatuhc.mechanics;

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
import io.github.greatericontop.greatuhc.modify.Modify;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ItemDropListener implements Listener {

    private final Random random;
    private final GreatUHCMain plugin;
    public ItemDropListener(GreatUHCMain plugin) {
        this.random = new Random();
        this.plugin = plugin;
    }

    public int randint(int min, int max) {
        return min + random.nextInt(max - min + 1);
    }

    private boolean active(Modify modify) {
        return plugin.gameManager.isActive(modify);
    }

    private int oreMultiplier() {
        return active(Modify.TRIPLE_ORE) ? 3 : 1;
    }

    private boolean isOre(Material material) {
        String name = material.name();
        return name.endsWith("_ORE") || name.equals("ANCIENT_DEBRIS") || name.equals("NETHER_QUARTZ_ORE");
    }

    @EventHandler()
    public void onBlockBreak(BlockBreakEvent event) {
        Material typeBroken = event.getBlock().getType();
        Player player = event.getPlayer();

        if (isOre(typeBroken) && plugin.gameManager.isParticipant(player.getUniqueId())) {
            plugin.statsManager.recordOre(player.getUniqueId());
        }

        if (typeBroken == Material.COAL_ORE || typeBroken == Material.DEEPSLATE_COAL_ORE
                || typeBroken == Material.COPPER_ORE || typeBroken == Material.DEEPSLATE_COPPER_ORE
                || typeBroken == Material.IRON_ORE || typeBroken == Material.DEEPSLATE_IRON_ORE
                || typeBroken == Material.GOLD_ORE || typeBroken == Material.DEEPSLATE_GOLD_ORE
                || typeBroken == Material.DIAMOND_ORE || typeBroken == Material.DEEPSLATE_DIAMOND_ORE
                || typeBroken == Material.EMERALD_ORE || typeBroken == Material.DEEPSLATE_EMERALD_ORE
                || typeBroken == Material.REDSTONE_ORE || typeBroken == Material.DEEPSLATE_REDSTONE_ORE
                || typeBroken == Material.LAPIS_ORE || typeBroken == Material.DEEPSLATE_LAPIS_ORE
                || typeBroken == Material.SAND
                || typeBroken == Material.GRAVEL
                || typeBroken == Material.OBSIDIAN
        ) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 700, 0));
        }

        if (typeBroken == Material.OBSIDIAN) {
            event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5), new ItemStack(Material.OBSIDIAN, 1));
        }
        if (typeBroken == Material.GRAVEL) {
            // +10% chance (19% total) for a flint
            if (Math.random() < 0.1) {
                event.setDropItems(false);
                event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5), new ItemStack(Material.FLINT, 1));
            }
        }

        // Copper is the only metal that is not smelted by the base rules.
        if (active(Modify.HOT_HANDS)
                && (typeBroken == Material.COPPER_ORE || typeBroken == Material.DEEPSLATE_COPPER_ORE)) {
            event.setDropItems(false);
            event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5),
                    new ItemStack(Material.COPPER_INGOT, oreMultiplier()));
            event.setExpToDrop(randint(1, 3));
        }
        if (typeBroken == Material.IRON_ORE || typeBroken == Material.DEEPSLATE_IRON_ORE) {
            event.setDropItems(false);
            int amount = Math.random() < 0.15 ? 2 : 1;
            amount += (plugin.uhcMiningModifier && Math.random() < 0.4) ? 1 : 0;
            event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5),
                    new ItemStack(Material.IRON_INGOT, amount * oreMultiplier()));
            event.setExpToDrop(randint(1, 2));
        }
        if (typeBroken == Material.GOLD_ORE || typeBroken == Material.DEEPSLATE_GOLD_ORE) {
            event.setDropItems(false);
            int amount = Math.random() < 0.05 ? 2 : 1;
            amount += (plugin.uhcMiningModifier && Math.random() < 0.3) ? 1 : 0;
            event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5),
                    new ItemStack(Material.GOLD_INGOT, amount * oreMultiplier()));
            event.setExpToDrop(randint(1, 3));
        }
        if (typeBroken == Material.DIAMOND_ORE || typeBroken == Material.DEEPSLATE_DIAMOND_ORE) {
            int extra = oreMultiplier() - 1;
            if (plugin.uhcMiningModifier && Math.random() < 0.4) {
                extra++;
            }
            if (extra > 0) {
                event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5),
                        new ItemStack(Material.DIAMOND, extra));
            }
        }
        if (typeBroken == Material.NETHER_GOLD_ORE) {
            event.setDropItems(false);
            if (Math.random() < 0.8) {
                event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5),
                        new ItemStack(Material.GOLD_NUGGET, 1 + (oreMultiplier() - 1) * 3));
            }
            event.setExpToDrop(randint(0, 1));
        }

        // triple_ore for the ores whose drops are still vanilla
        if (active(Modify.TRIPLE_ORE) && isOre(typeBroken) && !isMetalOre(typeBroken)) {
            ItemStack tool = player.getInventory().getItemInMainHand();
            List<ItemStack> vanilla = new ArrayList<>(event.getBlock().getDrops(tool, player));
            if (!vanilla.isEmpty()) {
                event.setDropItems(false);
                for (ItemStack stack : vanilla) {
                    event.getBlock().getWorld().dropItemNaturally(
                            event.getBlock().getLocation().add(0.5, 0.5, 0.5),
                            new ItemStack(stack.getType(), stack.getAmount() * oreMultiplier()));
                }
            }
        }

        // natural_talent: stone variants drop their cobblestone form, except with silk touch
        Material replacement = hasSilkTouch(player) ? null : naturalTalentDrop(typeBroken);
        if (replacement != null) {
            event.setDropItems(false);
            event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5),
                    new ItemStack(replacement, 1));
        }

        if (typeBroken == Material.OAK_LEAVES || typeBroken == Material.DARK_OAK_LEAVES) {
            if (Math.random() < 0.035) {
                event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5), new ItemStack(Material.APPLE, 1));
            }
        }
        if (typeBroken == Material.ACACIA_LEAVES
                || typeBroken == Material.AZALEA_LEAVES
                || typeBroken == Material.FLOWERING_AZALEA_LEAVES
                || typeBroken == Material.BIRCH_LEAVES
                || typeBroken == Material.JUNGLE_LEAVES
                || typeBroken == Material.SPRUCE_LEAVES
        ) {
            if (Math.random() < 0.01) {
                event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5), new ItemStack(Material.APPLE, 1));
            }
        }
    }

    /** Ores whose drops this listener already replaces, so triple_ore is applied there. */
    private boolean isMetalOre(Material material) {
        return switch (material) {
            case IRON_ORE, DEEPSLATE_IRON_ORE, GOLD_ORE, DEEPSLATE_GOLD_ORE, COPPER_ORE, DEEPSLATE_COPPER_ORE,
                 DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE, NETHER_GOLD_ORE -> true;
            default -> false;
        };
    }

    private boolean hasSilkTouch(Player player) {
        ItemStack tool = player.getInventory().getItemInMainHand();
        return tool.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SILK_TOUCH) > 0;
    }

    private Material naturalTalentDrop(Material broken) {
        if (!active(Modify.NATURAL_TALENT)) {
            return null;
        }
        return switch (broken) {
            case ANDESITE, DIORITE, GRANITE, TUFF -> Material.COBBLESTONE;
            case DEEPSLATE, TUFF_BRICKS, POLISHED_TUFF, CHISELED_TUFF -> Material.COBBLED_DEEPSLATE;
            case CALCITE, DRIPSTONE_BLOCK -> Material.COBBLESTONE;
            default -> null;
        };
    }

    @EventHandler()
    public void onDeathItemDrops(EntityDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.getType() == EntityType.SKELETON) {
            // additional arrows & small chance to drop a full durability bow
            event.getDrops().add(new ItemStack(Material.ARROW, randint(1, 5)));
            if (Math.random() < 0.15) {
                event.getDrops().add(new ItemStack(Material.BOW, 1));
            }
        }
        if (victim.getType() == EntityType.CREEPER) {
            // chance to get extra gunpowder
            if (Math.random() < 0.6) {
                event.getDrops().add(new ItemStack(Material.GUNPOWDER, 1));
            }
        }
        if (victim.getType() == EntityType.ENDERMAN) {
            // always drop a pearl
            if (event.getDrops().stream().noneMatch(itemStack -> itemStack.getType() == Material.ENDER_PEARL)) {
                event.getDrops().add(new ItemStack(Material.ENDER_PEARL, 1));
            }
        }
        // hot_hands: animals drop cooked meat
        if (active(Modify.HOT_HANDS)) {
            for (int i = 0; i < event.getDrops().size(); i++) {
                Material smelted = smeltedMeat(event.getDrops().get(i).getType());
                if (smelted != null) {
                    event.getDrops().get(i).setType(smelted);
                }
            }
        }
    }

    private Material smeltedMeat(Material raw) {
        return switch (raw) {
            case BEEF -> Material.COOKED_BEEF;
            case PORKCHOP -> Material.COOKED_PORKCHOP;
            case CHICKEN -> Material.COOKED_CHICKEN;
            case MUTTON -> Material.COOKED_MUTTON;
            case RABBIT -> Material.COOKED_RABBIT;
            case SALMON -> Material.COOKED_SALMON;
            case COD -> Material.COOKED_COD;
            default -> null;
        };
    }

    @EventHandler()
    public void onDeathExperienceDrops(EntityDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.getType() == EntityType.PLAYER) {
            Player victimPlayer = (Player) victim;
            // Players drop 100% their XP on death (with a much more generous limit of 0->40 levels).
            int totalXp = victimPlayer.getTotalExperience();
            event.setDroppedExp(Math.min(totalXp, 3000));
        } else {
            // All other entities drop more XP (probability rounded).
            double newXpRaw = event.getDroppedExp() * 1.4;
            int newXp = (int) newXpRaw;
            newXp += Math.random() < (newXpRaw - newXp) ? 1 : 0;
            event.setDroppedExp(newXp);
        }
    }

}
