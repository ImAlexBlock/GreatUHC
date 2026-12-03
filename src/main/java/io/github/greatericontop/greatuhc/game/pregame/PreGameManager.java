package io.github.greatericontop.greatuhc.game.pregame;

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
import io.github.greatericontop.greatuhc.game.GameManager;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.logging.Level;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class PreGameManager {

    public enum Kit {
        ARMORER, STONE_GEAR, ECOLOGIST, ENCHANTER, ARCHER, FIRE_LORD, MONSTER_TRAINER, FATE,
    }

    private final Random random;
    private List<Kit> enabledKits = List.of(Kit.ARMORER);

    private final GreatUHCMain plugin;
    public PreGameManager(GreatUHCMain plugin) {
        this.plugin = plugin;
        random = new Random();
        reloadKits();
    }

    private Map<UUID, Kit> playerKits = new HashMap<>();

    /** Re-reads {@code kits.enabled}. Kits that are not listed are never offered. */
    public void reloadKits() {
        List<Kit> kits = new ArrayList<>();
        for (String raw : plugin.getConfig().getStringList("kits.enabled")) {
            try {
                kits.add(Kit.valueOf(raw.toUpperCase()));
            } catch (IllegalArgumentException e) {
                plugin.console(Level.WARNING, plugin.i18n.trText("console.kit_unknown", raw));
            }
        }
        if (kits.isEmpty()) {
            plugin.console(Level.WARNING, plugin.i18n.trText("console.kits_empty"));
            kits.add(Kit.ARMORER);
        }
        enabledKits = List.copyOf(kits);
    }

    public List<Kit> getEnabledKits() {
        return enabledKits;
    }

    public boolean isEnabled(Kit kit) {
        return enabledKits.contains(kit);
    }

    public void resetKits() {
        playerKits.clear();
    }

    public Kit getPlayerKit(UUID player) {
        Kit kit = playerKits.get(player);
        if (kit == null || !isEnabled(kit)) {
            return randomEnabledKit();
        }
        return kit;
    }

    /** The kit this player explicitly chose this match, or null when none was chosen. */
    public Kit getChosenKit(UUID player) {
        Kit kit = playerKits.get(player);
        return kit != null && isEnabled(kit) ? kit : null;
    }

    public void setPlayerKit(UUID player, Kit kit) {
        if (isEnabled(kit)) {
            playerKits.put(player, kit);
        }
    }

    private Kit randomEnabledKit() {
        return enabledKits.get(random.nextInt(enabledKits.size()));
    }

    public void giveKitTo(Player player, boolean isEnhanced) {
        switch (getPlayerKit(player.getUniqueId())) {
            case ARMORER -> giveArmorerTo(player, isEnhanced);
            case STONE_GEAR -> giveStoneGearTo(player, isEnhanced);
            case ECOLOGIST -> giveEcologistTo(player, isEnhanced);
            case ENCHANTER -> giveEnchanterTo(player, isEnhanced);
            case ARCHER -> giveArcherTo(player, isEnhanced);
            case FIRE_LORD -> giveFireLordTo(player, isEnhanced);
            case MONSTER_TRAINER -> giveMonsterTrainerTo(player, isEnhanced);
            case FATE -> giveFateTo(player, isEnhanced);
        }
    }


    private void giveArmorerTo(Player player, boolean isEnhanced) {
        ItemStack leatherHelmet = new ItemStack(Material.LEATHER_HELMET, 1);
        ItemStack leatherChestplate = new ItemStack(Material.LEATHER_CHESTPLATE, 1);
        ItemStack leatherLeggings = new ItemStack(Material.LEATHER_LEGGINGS, 1);
        ItemStack leatherBoots = new ItemStack(Material.LEATHER_BOOTS, 1);
        if (isEnhanced) {
            switch (random.nextInt(4)) {
                case 0 -> leatherHelmet = new ItemStack(Material.IRON_HELMET, 1);
                case 1 -> leatherChestplate = new ItemStack(Material.IRON_CHESTPLATE, 1);
                case 2 -> leatherLeggings = new ItemStack(Material.IRON_LEGGINGS, 1);
                case 3 -> leatherBoots = new ItemStack(Material.IRON_BOOTS, 1);
            }
        }
        leatherHelmet.addEnchantment(Enchantment.PROTECTION, 1);
        leatherHelmet.addEnchantment(Enchantment.UNBREAKING, 1);
        leatherChestplate.addEnchantment(Enchantment.PROTECTION, 1);
        leatherChestplate.addEnchantment(Enchantment.UNBREAKING, 1);
        leatherLeggings.addEnchantment(Enchantment.PROTECTION, 1);
        leatherLeggings.addEnchantment(Enchantment.UNBREAKING, 1);
        leatherBoots.addEnchantment(Enchantment.PROTECTION, 1);
        leatherBoots.addEnchantment(Enchantment.UNBREAKING, 1);
        player.getInventory().addItem(leatherHelmet, leatherChestplate, leatherLeggings, leatherBoots);
    }
    private void giveStoneGearTo(Player player, boolean isEnhanced) {
        ItemStack sword = new ItemStack(Material.STONE_SWORD);
        ItemStack pick = new ItemStack(Material.STONE_PICKAXE);
        ItemStack axe = new ItemStack(Material.STONE_AXE);
        ItemStack shovel = new ItemStack(Material.STONE_SHOVEL);
        if (isEnhanced) {
            switch (random.nextInt(4)) {
                case 0 -> sword = new ItemStack(Material.IRON_SWORD);
                case 1 -> pick = new ItemStack(Material.IRON_PICKAXE);
                case 2 -> axe = new ItemStack(Material.IRON_AXE);
                case 3 -> shovel = new ItemStack(Material.IRON_SHOVEL);
            }
        }
        sword.addEnchantment(Enchantment.UNBREAKING, 1);
        pick.addEnchantment(Enchantment.EFFICIENCY, 2);
        pick.addEnchantment(Enchantment.UNBREAKING, 1);
        axe.addEnchantment(Enchantment.EFFICIENCY, 2);
        axe.addEnchantment(Enchantment.UNBREAKING, 1);
        shovel.addEnchantment(Enchantment.EFFICIENCY, 2);
        shovel.addEnchantment(Enchantment.UNBREAKING, 1);
        player.getInventory().addItem(sword, pick, axe, shovel);
    }
    private void giveEcologistTo(Player player, boolean isEnhanced) {
        ItemStack lilyPad = new ItemStack(Material.LILY_PAD, 64);
        ItemStack oakLog = new ItemStack(Material.OAK_LOG, 20);
        ItemStack apple = new ItemStack(Material.APPLE, 3);
        ItemStack sugarCane = new ItemStack(Material.SUGAR_CANE, 3);
        ItemStack stonePickaxe = new ItemStack(Material.STONE_PICKAXE);
        stonePickaxe.addEnchantment(Enchantment.EFFICIENCY, 1);
        player.getInventory().addItem(lilyPad, oakLog, apple, sugarCane, stonePickaxe);
        if (isEnhanced) {
            double d = random.nextDouble();
            if (d < 0.15) { // 15%
                player.getInventory().addItem(new ItemStack(Material.CARROT, 3));
            } else if (d < 0.425) { // 27.5%
                player.getInventory().addItem(new ItemStack(Material.COW_SPAWN_EGG, 6));
            } else if (d < 0.7) { // 27.5%
                player.getInventory().addItem(new ItemStack(Material.CHICKEN_SPAWN_EGG, 6));
            } else { // 30%
                player.getInventory().addItem(new ItemStack(Material.COAL_BLOCK, 5));
            }
        }
    }
    private void giveEnchanterTo(Player player, boolean isEnhanced) {
        ItemStack leather = new ItemStack(Material.LEATHER, 6);
        ItemStack sugarCane = new ItemStack(Material.SUGAR_CANE, 12);
        ItemStack experienceBottle = new ItemStack(Material.EXPERIENCE_BOTTLE, 30);
        ItemStack stonePickaxe = new ItemStack(Material.STONE_PICKAXE);
        stonePickaxe.addEnchantment(Enchantment.EFFICIENCY, 1);
        player.getInventory().addItem(leather, sugarCane, experienceBottle, stonePickaxe);
        if (isEnhanced) {
            switch (random.nextInt(3)) {
                case 0 -> player.getInventory().addItem(new ItemStack(Material.OBSIDIAN, 2));
                case 1 -> player.getInventory().addItem(new ItemStack(Material.BOOK, 4));
                case 2 -> {
                    ItemStack enchantedBook = new ItemStack(Material.ENCHANTED_BOOK, 1);
                    EnchantmentStorageMeta im = (EnchantmentStorageMeta) enchantedBook.getItemMeta();
                    Enchantment[] enchants = {
                            Enchantment.SHARPNESS, Enchantment.KNOCKBACK, Enchantment.SWEEPING_EDGE,
                            Enchantment.PROTECTION, Enchantment.PROJECTILE_PROTECTION,
                            Enchantment.POWER, Enchantment.PUNCH};
                    im.addStoredEnchant(enchants[random.nextInt(enchants.length)], 1, true);
                    enchantedBook.setItemMeta(im);
                    player.getInventory().addItem(enchantedBook);
                }
            }
        }
    }
    private void giveArcherTo(Player player, boolean isEnhanced) {
        ItemStack string = new ItemStack(Material.STRING, 3);
        ItemStack feather = new ItemStack(Material.FEATHER, 7);
        ItemStack shovel = new ItemStack(Material.STONE_SHOVEL);
        shovel.addEnchantment(Enchantment.EFFICIENCY, 1);
        player.getInventory().addItem(string, feather, shovel);
        if (isEnhanced) {
            switch (random.nextInt(3)) {
                case 0 -> player.getInventory().addItem(new ItemStack(Material.FLINT, 5));
                case 1 -> player.getInventory().addItem(new ItemStack(Material.BONE, 4));
                case 2 -> player.getInventory().addItem(new ItemStack(Material.ARROW, random.nextInt(33) + 32)); // 32-64
            }
        }
    }
    private void giveFireLordTo(Player player, boolean isEnhanced) {
        ItemStack woodSword = new ItemStack(Material.WOODEN_SWORD, 1);
        woodSword.addEnchantment(Enchantment.FIRE_ASPECT, 1);
        ItemStack lava = new ItemStack(Material.LAVA_BUCKET, 1);
        ItemStack flintAndSteel = new ItemStack(Material.FLINT_AND_STEEL, 1);
        player.getInventory().addItem(woodSword, lava, lava, lava, lava, lava, flintAndSteel);
        if (isEnhanced) {
            player.getInventory().addItem(new ItemStack(Material.BLAZE_ROD, 2));
        }
    }
    private void giveMonsterTrainerTo(Player player, boolean isEnhanced) {
        ItemStack zombieEgg = new ItemStack(Material.ZOMBIE_SPAWN_EGG, 2);
        ItemStack skeletonEgg = new ItemStack(Material.SKELETON_SPAWN_EGG, 2);
        ItemStack spiderEgg = new ItemStack(Material.SPIDER_SPAWN_EGG, 2);
        ItemStack creeperEgg = new ItemStack(Material.CREEPER_SPAWN_EGG, 2);
        player.getInventory().addItem(zombieEgg, skeletonEgg, spiderEgg, creeperEgg);
        if (isEnhanced) {
            switch (random.nextInt(3)) {
                case 0 -> player.getInventory().addItem(new ItemStack(Material.ENDER_PEARL, 1));
                case 1 -> player.getInventory().addItem(new ItemStack(Material.MAGMA_CREAM, 2));
                case 2 -> player.getInventory().addItem(new ItemStack(Material.SLIME_BALL, 4));
            }
        }
    }
    private void giveFateTo(Player player, boolean isEnhanced) {
        ItemStack superXPBottles = new ItemStack(Material.EXPERIENCE_BOTTLE, 32);
        ItemMeta im = superXPBottles.getItemMeta();
        im.displayName(plugin.i18n.tr("item.super_xp_bottle"));
        io.github.greatericontop.greatuhc.customitems.ItemIdUtil.setId(im, "SUPER_XP_BOTTLE");
        superXPBottles.setItemMeta(im);
        player.getInventory().addItem(
                new ItemStack(Material.MOSSY_COBBLESTONE, isEnhanced ? 126 : 63),
                new ItemStack(Material.JUKEBOX, isEnhanced ? 18 : 9),
                new ItemStack(Material.PLAYER_HEAD, isEnhanced ? 20 : 11),
                new ItemStack(Material.GOLD_INGOT, isEnhanced ? 48 : 32),
                new ItemStack(Material.APPLE, isEnhanced ? 5 : 3),
                new ItemStack(Material.OAK_PLANKS, 64),
                new ItemStack(Material.IRON_INGOT, 32),
                new ItemStack(Material.ANVIL, 1),
                superXPBottles,
                new ItemStack(Material.PAPER, isEnhanced ? 24 : 12),
                new ItemStack(Material.FLINT, isEnhanced ? 4 : 2),
                new ItemStack(Material.BOW, 1),
                new ItemStack(Material.ARROW, 48)
        );
    }


    /** Kit selection phase, run inside the fresh match world. */
    public static void startPreGame(GameManager gameManager) {
        GreatUHCMain plugin = gameManager.getPlugin();
        World overworld = gameManager.getOverworld();

        Bukkit.broadcast(plugin.i18n.tr("game.starting",
                String.valueOf(plugin.getConfig().getInt("pre_game_time", 900) / 20)));

        overworld.getWorldBorder().setSize(30.0);
        overworld.getWorldBorder().setCenter(2000.0, 2000.0);
        overworld.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        overworld.setTime(6000L);

        for (int x = 1985; x < 2015; x++) {
            for (int z = 1985; z < 2015; z++) {
                overworld.getBlockAt(x, 319, z).setType(Material.AIR);
                overworld.getBlockAt(x, 318, z).setType(Material.BEDROCK);
            }
        }

        for (UUID uuid : gameManager.getParticipants()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            player.getInventory().clear();
            ItemStack kitSelector = KitSelectorGUIListener.buildSelectorItem(plugin);
            ItemStack sword = new ItemStack(Material.NETHERITE_SWORD, 1);
            ItemStack craftingTable = new ItemStack(Material.CRAFTING_TABLE, 1);
            player.getInventory().addItem(kitSelector, sword, craftingTable);

            // extra effects for pre-game fighting
            player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 999999, 4));
            player.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, 999999, 0));
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 999999, 4));

            player.setGameMode(GameMode.SURVIVAL);
            player.undiscoverRecipes(player.getDiscoveredRecipes());
            player.performCommand("uhcrecipes");
            player.teleport(new Location(overworld, 2000.0, 320.0, 2000.0));
        }

        plugin.deathmatchBlockDespawn.reset();
    }
}
