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
import io.github.greatericontop.greatuhc.customitems.Crafts;
import io.github.greatericontop.greatuhc.modify.Modify;
import io.github.greatericontop.greatuhc.util.GameUtils;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.UUID;
import java.util.logging.Level;

public class GracePeriod {

    public static void start(GameManager gameManager) {
        GreatUHCMain plugin = gameManager.getPlugin();
        World overworld = gameManager.getOverworld();
        World nether = gameManager.getNether();

        Bukkit.broadcast(plugin.i18n.tr("game.grace"));

        // Initialization stuff
        overworld.setGameRule(GameRule.NATURAL_REGENERATION, false);
        nether.setGameRule(GameRule.NATURAL_REGENERATION, false);
        overworld.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        overworld.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        nether.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        overworld.setGameRule(GameRule.SHOW_DEATH_MESSAGES, false);
        nether.setGameRule(GameRule.SHOW_DEATH_MESSAGES, false);

        // Borders
        overworld.getWorldBorder().setSize(plugin.getConfig().getDouble("overworld_main_border_start"));
        overworld.getWorldBorder().setCenter(0.0, 0.0);
        overworld.getWorldBorder().setDamageAmount(0.0);
        nether.getWorldBorder().setSize(plugin.getConfig().getDouble("nether_main_border_start"));
        nether.getWorldBorder().setCenter(0.0, 0.0);
        nether.getWorldBorder().setDamageAmount(0.0);

        plugin.craftLimiter.clearMatch();

        // Modifiers
        ItemStack randomUltimate = null;
        if (plugin.uhcRandomUltimate) {
            randomUltimate = Crafts.getRandomUltimate();
        }
        ItemStack startingHeads = null;
        if (plugin.uhcStartingHeads) {
            startingHeads = new ItemStack(Material.PLAYER_HEAD, 3);
            SkullMeta im = (SkullMeta) startingHeads.getItemMeta();
            im.setOwningPlayer(Bukkit.getOfflinePlayer("MHF_Villager"));
            im.displayName(plugin.i18n.itemName("item.starting_head", "item.use_hint"));
            startingHeads.setItemMeta(im);
        }

        for (UUID uuid : gameManager.getParticipants()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            // Stay in adventure while the spawn chunks load, so nobody can break the lobby fence.
            player.setGameMode(GameMode.ADVENTURE);
            player.getInventory().clear();
            var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealth != null) {
                maxHealth.setBaseValue(40.0);
            }
            var attackSpeed = player.getAttribute(Attribute.ATTACK_SPEED);
            if (attackSpeed != null) {
                attackSpeed.setBaseValue(plugin.uhcOldPvp ? 99.0 : 4.0);
            }

            for (PotionEffect effect : player.getActivePotionEffects()) {
                player.removePotionEffect(effect.getType());
            }

            gameManager.getPreGameManager().giveKitTo(player, plugin.uhcEnhancedKits);
            plugin.modifyManager.applyPlayerStart(gameManager, player);
            if (randomUltimate != null) {
                player.sendMessage(plugin.i18n.tr("game.random_ultimate"));
                player.getInventory().addItem(randomUltimate);
            }
            if (startingHeads != null) {
                player.sendMessage(plugin.i18n.tr("game.starting_heads"));
                player.getInventory().addItem(startingHeads);
            }
        }

        gameManager.beginPendingPlacements();
        int startupId = gameManager.getStartupId();
        GameUtils.spreadGroupsAsync(plugin, overworld, 0, 0,
                plugin.getConfig().getDouble("main_spread_min"),
                plugin.getConfig().getDouble("main_spread_max"),
                plugin.teamManager.aliveGroups(gameManager.getAlivePlayers()), startupId,
                result -> finishSpread(gameManager, overworld, startupId, result));
    }

    /** Survival, grace effects, and start protections for one participant. */
    public static void applyGraceStart(GameManager gameManager, Player player) {
        player.setGameMode(GameMode.SURVIVAL);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, 18_000, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 18_000, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 18_000, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 18_000, 3));
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 200, 4));
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 200, 4));
        player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 200, 1));
    }

    /** Main thread: every participant is inside the match world, so the normal grace rules can start. */
    private static void finishSpread(GameManager gameManager, World overworld, int startupId,
                                     GameUtils.SpreadResult result) {
        GreatUHCMain plugin = gameManager.getPlugin();
        if (result.cancelled() || !gameManager.isCurrentStartup(startupId)
                || gameManager.getOverworld() != overworld) {
            return;
        }
        if (result.failures() > 0) {
            plugin.console(Level.SEVERE, plugin.i18n.trText("console.spread_failed", result.failures()));
            gameManager.stop();
            return;
        }
        if (result.fallbacks() > 0) {
            plugin.console(Level.WARNING, plugin.i18n.trText("console.spread_fallback", result.fallbacks()));
        }
        gameManager.markPrepared();
        for (Player player : gameManager.getAlivePlayers()) {
            applyGraceStart(gameManager, player);
        }

        // Don't let players move for 10 seconds (slowness doesn't work due to the momentum gained by jumping)
        GameUtils.freezePlayers(plugin, 200);
        gameManager.scheduleModifyReveal(startupId);

        // Rated matches apply their handicap once everyone is in the world.
        gameManager.ratedPlayers = null;
        plugin.ratingManager.clearHandicaps();
        if (gameManager.isActive(Modify.DYNAMIC_BALANCE)) {
            Bukkit.broadcast(plugin.i18n.tr("rating.rated_game"));
            Player[] players = gameManager.getAlivePlayers().toArray(new Player[0]);
            gameManager.ratedPlayers = players;
            plugin.ratingManager.applyHandicaps(players);
        }
    }
}
