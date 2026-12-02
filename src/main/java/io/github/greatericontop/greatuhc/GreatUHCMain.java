package io.github.greatericontop.greatuhc;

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

import io.github.greatericontop.greatuhc.customitems.AndurilItemListener;
import io.github.greatericontop.greatuhc.customitems.ArtemisItemListener;
import io.github.greatericontop.greatuhc.customitems.AresItemListener;
import io.github.greatericontop.greatuhc.customitems.AssassinsBladeListener;
import io.github.greatericontop.greatuhc.customitems.CraftLimiter;
import io.github.greatericontop.greatuhc.customitems.CraftNotifications;
import io.github.greatericontop.greatuhc.customitems.Crafts;
import io.github.greatericontop.greatuhc.customitems.DeathScytheItemListener;
import io.github.greatericontop.greatuhc.customitems.DragonArmorListener;
import io.github.greatericontop.greatuhc.customitems.DragonSwordListener;
import io.github.greatericontop.greatuhc.customitems.ExcaliburItemListener;
import io.github.greatericontop.greatuhc.customitems.ExodusItemListener;
import io.github.greatericontop.greatuhc.customitems.ExpertSealListener;
import io.github.greatericontop.greatuhc.customitems.ItemBloodlustListener;
import io.github.greatericontop.greatuhc.customitems.ItemEnhancementBookListener;
import io.github.greatericontop.greatuhc.customitems.ItemSugarCookieListener;
import io.github.greatericontop.greatuhc.customitems.ItemVitalityListener;
import io.github.greatericontop.greatuhc.customitems.PeriodicItemUpgradeListener;
import io.github.greatericontop.greatuhc.customitems.ScorpionItemListener;
import io.github.greatericontop.greatuhc.customitems.WarlockItemListener;
import io.github.greatericontop.greatuhc.game.ConnectionListener;
import io.github.greatericontop.greatuhc.game.DeathProcessor;
import io.github.greatericontop.greatuhc.game.GameManager;
import io.github.greatericontop.greatuhc.game.StartCommand;
import io.github.greatericontop.greatuhc.game.pregame.KitSelectorGUIListener;
import io.github.greatericontop.greatuhc.game.pregame.PreGameManager;
import io.github.greatericontop.greatuhc.i18n.I18n;
import io.github.greatericontop.greatuhc.mechanics.AbsorptionEffectFix;
import io.github.greatericontop.greatuhc.mechanics.AntiAnvil;
import io.github.greatericontop.greatuhc.mechanics.BreedBabyAnimals;
import io.github.greatericontop.greatuhc.mechanics.CustomHealingListener;
import io.github.greatericontop.greatuhc.mechanics.DeathmatchBlockDespawn;
import io.github.greatericontop.greatuhc.mechanics.DiamondSpreading;
import io.github.greatericontop.greatuhc.mechanics.GracePeriodProtectionListener;
import io.github.greatericontop.greatuhc.mechanics.HungerListener;
import io.github.greatericontop.greatuhc.mechanics.InstaboomTNT;
import io.github.greatericontop.greatuhc.mechanics.ItemDropListener;
import io.github.greatericontop.greatuhc.mechanics.LootChestListener;
import io.github.greatericontop.greatuhc.mechanics.MobSpawning;
import io.github.greatericontop.greatuhc.mechanics.OldPVP;
import io.github.greatericontop.greatuhc.mechanics.PlayerDeathListener;
import io.github.greatericontop.greatuhc.mechanics.ScuffedNoEndermanTeleport;
import io.github.greatericontop.greatuhc.mechanics.UHCCustomDamage;
import io.github.greatericontop.greatuhc.mechanics.WorldBorderDamage;
import io.github.greatericontop.greatuhc.modify.CraftModifyListener;
import io.github.greatericontop.greatuhc.modify.CrazyEnchantListener;
import io.github.greatericontop.greatuhc.modify.DamageModifyListener;
import io.github.greatericontop.greatuhc.modify.GoldenLeavesListener;
import io.github.greatericontop.greatuhc.modify.LumberjackListener;
import io.github.greatericontop.greatuhc.modify.ModifyManager;
import io.github.greatericontop.greatuhc.rating.RatingCommand;
import io.github.greatericontop.greatuhc.rating.RatingManager;
import io.github.greatericontop.greatuhc.rating.TrueDamageHandicapListener;
import io.github.greatericontop.greatuhc.storage.Database;
import io.github.greatericontop.greatuhc.storage.StatsManager;
import io.github.greatericontop.greatuhc.worldgentweaks.CustomSugarcane;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.util.logging.Level;

public class GreatUHCMain extends JavaPlugin {

    public boolean uhcDoubleHeads = false;
    public boolean uhcPowerfulHeads = false;
    public boolean uhcMiningModifier = false;
    public boolean uhcStartingHeads = false;
    public boolean uhcRandomUltimate = false;
    public boolean uhcFastReflexes = true;
    public boolean uhcEnhancedKits = false;
    public boolean debugMode = false;

    public I18n i18n = null;
    public Database database = null;
    public StatsManager statsManager = null;
    public ModifyManager modifyManager = null;
    public DeathProcessor deathProcessor = null;
    public LootChestListener lootChests = null;

    public CraftLimiter craftLimiter = null;
    public CraftNotifications craftNotifications = null;
    public FightingDisplay fightingDisplay = null;
    public GameManager gameManager = null;

    public DeathmatchBlockDespawn deathmatchBlockDespawn = null;
    public WorldBorderDamage worldBorderDamage = null;

    public RatingManager ratingManager = null;

    private GoldenLeavesListener goldenLeaves = null;

    public GoldenLeavesListener getGoldenLeaves() {
        return goldenLeaves;
    }

    public void debugMsg(Player player, String str, Object... args) {
        if (debugMode) {
            player.sendMessage(i18n.tr("command.debug", String.format(str, args)));
        }
    }

    @Override
    public void onEnable() {

        this.saveDefaultConfig();
        this.getConfig().options().copyDefaults(true);
        this.saveConfig();

        i18n = new I18n(this);
        i18n.load();

        database = new Database(this);
        try {
            database.connect();
        } catch (RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not connect to the database", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        statsManager = new StatsManager(this, database);
        statsManager.loadAll();
        importLegacyRatings();

        modifyManager = new ModifyManager(this);
        deathProcessor = new DeathProcessor(this);
        lootChests = new LootChestListener(this);

        PreGameManager preGameManager = new PreGameManager(this);
        this.getServer().getPluginManager().registerEvents(new KitSelectorGUIListener(this, preGameManager), this);
        gameManager = new GameManager(this, preGameManager);
        gameManager.registerRunnable();
        gameManager.getMatchWorldManager().deleteStaleWorlds();
        this.getServer().getPluginManager().registerEvents(gameManager.getLobbyManager(), this);
        gameManager.getLobbyManager().registerChannel();
        this.getServer().getPluginManager().registerEvents(new ConnectionListener(this), this);
        this.getServer().getPluginManager().registerEvents(gameManager.getOfflineBodies(), this);
        lootChests.registerRunnable();
        this.getServer().getPluginManager().registerEvents(lootChests, this);

        this.getServer().getPluginManager().registerEvents(new Crafts(), this);
        craftLimiter = new CraftLimiter(this);
        this.getServer().getPluginManager().registerEvents(craftLimiter, this);
        craftNotifications = new CraftNotifications();
        craftNotifications.setPlugin(this);
        this.getServer().getPluginManager().registerEvents(craftNotifications, this);

        this.getServer().getPluginManager().registerEvents(new ItemBloodlustListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ItemEnhancementBookListener(), this);
        this.getServer().getPluginManager().registerEvents(new ItemSugarCookieListener(), this);
        this.getServer().getPluginManager().registerEvents(new ItemVitalityListener(), this);
        this.getServer().getPluginManager().registerEvents(new PeriodicItemUpgradeListener(gameManager), this);

        // Ultimate item abilities (ported from WeaponMaster)
        new AndurilItemListener(this).registerRunnable();
        this.getServer().getPluginManager().registerEvents(new AresItemListener(), this);
        this.getServer().getPluginManager().registerEvents(new ArtemisItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new AssassinsBladeListener(), this);
        this.getServer().getPluginManager().registerEvents(new DeathScytheItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new DragonArmorListener(), this);
        this.getServer().getPluginManager().registerEvents(new DragonSwordListener(), this);
        this.getServer().getPluginManager().registerEvents(new ExcaliburItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ExodusItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ExpertSealListener(), this);
        this.getServer().getPluginManager().registerEvents(new ScorpionItemListener(), this);
        new WarlockItemListener(this).registerRunnable();

        this.getServer().getPluginManager().registerEvents(new AbsorptionEffectFix(this), this);
        this.getServer().getPluginManager().registerEvents(new AntiAnvil(), this);
        this.getServer().getPluginManager().registerEvents(new BreedBabyAnimals(), this);
        this.getServer().getPluginManager().registerEvents(new CustomHealingListener(this), this);
        this.getServer().getPluginManager().registerEvents(new DiamondSpreading(), this);
        GracePeriodProtectionListener gracePeriodProtectionListener = new GracePeriodProtectionListener(gameManager);
        this.getServer().getPluginManager().registerEvents(gracePeriodProtectionListener, this);
        gracePeriodProtectionListener.registerClearingRunnable(this);
        this.getServer().getPluginManager().registerEvents(new HungerListener(), this);
        this.getServer().getPluginManager().registerEvents(new InstaboomTNT(this), this);
        this.getServer().getPluginManager().registerEvents(new ItemDropListener(this), this);
        this.getServer().getPluginManager().registerEvents(new MobSpawning(), this);
        this.getServer().getPluginManager().registerEvents(new OldPVP(), this);
        this.getServer().getPluginManager().registerEvents(new PlayerDeathListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ScuffedNoEndermanTeleport(), this);
        this.getServer().getPluginManager().registerEvents(new UHCCustomDamage(this), this);

        this.getServer().getPluginManager().registerEvents(new CustomSugarcane(this), this);

        // Modifies
        this.getServer().getPluginManager().registerEvents(new CraftModifyListener(this), this);
        this.getServer().getPluginManager().registerEvents(new CrazyEnchantListener(this), this);
        this.getServer().getPluginManager().registerEvents(new DamageModifyListener(this), this);
        this.getServer().getPluginManager().registerEvents(new LumberjackListener(this), this);
        goldenLeaves = new GoldenLeavesListener(this);
        this.getServer().getPluginManager().registerEvents(goldenLeaves, this);

        fightingDisplay = new FightingDisplay(this);
        this.getServer().getPluginManager().registerEvents(fightingDisplay, this);

        ratingManager = new RatingManager(this);
        this.getServer().getPluginManager().registerEvents(ratingManager, this);
        this.getServer().getPluginManager().registerEvents(new TrueDamageHandicapListener(ratingManager), this);

        deathmatchBlockDespawn = new DeathmatchBlockDespawn(this);
        this.getServer().getPluginManager().registerEvents(deathmatchBlockDespawn, this);
        worldBorderDamage = new WorldBorderDamage(this);
        worldBorderDamage.registerRunnable();

        GreatUHCCommand greatUHCCommand = new GreatUHCCommand(this);
        this.getCommand("greatuhc").setExecutor(greatUHCCommand);
        this.getCommand("greatuhc").setTabCompleter(greatUHCCommand);
        this.getCommand("uhcrecipes").setExecutor(new RecipesCommand(this));
        this.getCommand("uhcstart").setExecutor(new StartCommand(this));
        RatingCommand ratingCommand = new RatingCommand(this);
        this.getCommand("uhcrating").setExecutor(ratingCommand);
        this.getCommand("uhcrating").setTabCompleter(ratingCommand);
        UHCTopCommand topCommand = new UHCTopCommand(this);
        this.getCommand("uhctop").setExecutor(topCommand);
        this.getCommand("uhctop").setTabCompleter(topCommand);

        new Placeholders(this).register();

        new BukkitRunnable() {
            public void run() {
                Crafts.registerCrafts(); // need to wait a few ticks because this needs to run AFTER other plugins initialize
                craftNotifications.initializeCraftLists();
                craftLimiter.init();
                getLogger().info("Crafts ready!");
            }
        }.runTaskLater(this, 10L);

        Bukkit.getScheduler().runTaskTimer(this, this::saveAll, 2400L, 2400L);

        this.getLogger().info("GreatUHC finished setting up!");
    }

    @Override
    public void onDisable() {
        saveAll();
        if (statsManager != null) {
            statsManager.flush();
        }
        if (database != null) {
            database.close();
        }
    }

    public void saveAll() {
        this.saveConfig();
        if (statsManager != null) {
            statsManager.flush();
        }
    }

    private void importLegacyRatings() {
        File legacy = new File(getDataFolder(), "ratings.yml");
        if (!legacy.isFile()) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(legacy);
        int imported = statsManager.importLegacy(config);
        if (imported == 0) {
            getLogger().warning("ratings.yml exists but the database already has ratings; leaving the file untouched");
            return;
        }
        File migrated = new File(getDataFolder(), "ratings.yml.migrated");
        if (legacy.renameTo(migrated)) {
            getLogger().info("Imported " + imported + " ratings into the database and renamed ratings.yml");
        } else {
            getLogger().warning("Imported " + imported + " ratings but could not rename ratings.yml");
        }
    }

    public void doReload() {
        this.reloadConfig();
        i18n.load();
        gameManager.getPreGameManager().reloadKits();
        ratingManager.reloadHyperparameters();
        deathmatchBlockDespawn.reloadFromConfig();
        worldBorderDamage.reloadFromConfig();
        if (goldenLeaves != null) {
            goldenLeaves.clear();
        }
    }

}
