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
import io.github.greatericontop.greatuhc.game.ConfigGUI;
import io.github.greatericontop.greatuhc.game.DebugCraftChest;
import io.github.greatericontop.greatuhc.game.DeathProcessor;
import io.github.greatericontop.greatuhc.game.GameManager;
import io.github.greatericontop.greatuhc.game.SpectatorMenu;
import io.github.greatericontop.greatuhc.game.pregame.KitSelectorGUIListener;
import io.github.greatericontop.greatuhc.game.pregame.PreGameManager;
import io.github.greatericontop.greatuhc.i18n.I18n;
import io.github.greatericontop.greatuhc.mechanics.AbsorptionEffectFix;
import io.github.greatericontop.greatuhc.mechanics.AntiAnvil;
import io.github.greatericontop.greatuhc.mechanics.BreedBabyAnimals;
import io.github.greatericontop.greatuhc.mechanics.CustomHealingListener;
import io.github.greatericontop.greatuhc.mechanics.CustomItemPlaceGuard;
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
import io.github.greatericontop.greatuhc.scoreboard.SidebarService;
import io.github.greatericontop.greatuhc.storage.Database;
import io.github.greatericontop.greatuhc.storage.StatsManager;
import io.github.greatericontop.greatuhc.team.TeamCommand;
import io.github.greatericontop.greatuhc.team.TeamManager;
import io.github.greatericontop.greatuhc.team.TeamMenu;
import io.github.greatericontop.greatuhc.worldgen.WorldgenPack;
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
    public boolean uhcOldPvp = true;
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
    public DebugCraftChest debugCrafts = null;
    public ConfigGUI configGui = null;
    public SpectatorMenu spectatorMenu = null;
    public KitSelectorGUIListener kitSelectorListener = null;
    public FightingDisplay fightingDisplay = null;
    public GameManager gameManager = null;

    public DeathmatchBlockDespawn deathmatchBlockDespawn = null;
    public WorldBorderDamage worldBorderDamage = null;

    public RatingManager ratingManager = null;
    public SidebarService sidebar = null;
    public TeamManager teamManager = null;
    public TeamMenu teamMenu = null;
    public io.github.greatericontop.greatuhc.game.ModifyMenu modifyMenu = null;

    private GoldenLeavesListener goldenLeaves = null;

    public GoldenLeavesListener getGoldenLeaves() {
        return goldenLeaves;
    }

    public void debugMsg(Player player, String str, Object... args) {
        if (debugMode) {
            player.sendMessage(i18n.tr("command.debug", String.format(str, args)));
        }
    }

    /**
     * One console line with the plugin tag. Paper writes console-sender output to logs/latest.log too,
     * so this never duplicates a getLogger() line.
     */
    public void console(Level level, String message) {
        String tag = level == Level.WARNING ? "\u00a7e\u8b66\u544a"
                : level == Level.SEVERE ? "\u00a7c\u9519\u8bef"
                : "\u00a7a\u4fe1\u606f";
        Bukkit.getConsoleSender().sendMessage("\u00a78[\u00a7bGreatUHC\u00a78] " + tag + " \u00a7f" + message);
    }

    @Override
    public void onLoad() {
        // Runs before the level loader reads <world>/datapacks/, which is the only window in which
        // a generated datapack can override the worldgen registries. No i18n yet; use the logger.
        WorldgenPack.apply(this, true);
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
            String consoleMessage = i18n.trText("console.db_connect_failed");
            console(Level.SEVERE, consoleMessage);
            getLogger().log(Level.SEVERE, consoleMessage, e);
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
        kitSelectorListener = new KitSelectorGUIListener(this, preGameManager);
        this.getServer().getPluginManager().registerEvents(kitSelectorListener, this);
        modifyMenu = new io.github.greatericontop.greatuhc.game.ModifyMenu(this);
        this.getServer().getPluginManager().registerEvents(modifyMenu, this);
        gameManager = new GameManager(this, preGameManager);
        gameManager.registerRunnable();
        // Players already online at enable (a /reload) never fire a join event, so attach them here.
        for (Player player : Bukkit.getOnlinePlayers()) {
            gameManager.showBossBar(player);
        }
        gameManager.getMatchWorldManager().deleteStaleWorlds();
        this.getServer().getPluginManager().registerEvents(gameManager.getLobbyManager(), this);
        gameManager.getLobbyManager().registerChannel();
        gameManager.getLobbyManager().prepareLobby();
        this.getServer().getPluginManager().registerEvents(new ConnectionListener(this), this);
        this.getServer().getPluginManager().registerEvents(gameManager.getOfflineBodies(), this);
        lootChests.registerRunnable();
        this.getServer().getPluginManager().registerEvents(lootChests, this);
        debugCrafts = new DebugCraftChest(this);
        this.getServer().getPluginManager().registerEvents(debugCrafts, this);
        configGui = new ConfigGUI(this);
        this.getServer().getPluginManager().registerEvents(configGui, this);
        spectatorMenu = new SpectatorMenu(this);
        this.getServer().getPluginManager().registerEvents(spectatorMenu, this);
        this.getServer().getPluginManager().registerEvents(new CustomItemPlaceGuard(), this);

        this.getServer().getPluginManager().registerEvents(new Crafts(), this);
        craftLimiter = new CraftLimiter(this);
        this.getServer().getPluginManager().registerEvents(craftLimiter, this);
        craftNotifications = new CraftNotifications();
        craftNotifications.setPlugin(this);
        this.getServer().getPluginManager().registerEvents(craftNotifications, this);

        this.getServer().getPluginManager().registerEvents(new ItemBloodlustListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ItemEnhancementBookListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ItemSugarCookieListener(), this);
        this.getServer().getPluginManager().registerEvents(new ItemVitalityListener(), this);
        this.getServer().getPluginManager().registerEvents(new PeriodicItemUpgradeListener(gameManager), this);

        // Ultimate item abilities (ported from WeaponMaster)
        new AndurilItemListener(this).registerRunnable();
        this.getServer().getPluginManager().registerEvents(new AresItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ArtemisItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new AssassinsBladeListener(), this);
        this.getServer().getPluginManager().registerEvents(new DeathScytheItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new DragonArmorListener(), this);
        this.getServer().getPluginManager().registerEvents(new DragonSwordListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ExcaliburItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ExodusItemListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ExpertSealListener(this), this);
        this.getServer().getPluginManager().registerEvents(new ScorpionItemListener(this), this);
        new WarlockItemListener(this).registerRunnable();

        this.getServer().getPluginManager().registerEvents(new AbsorptionEffectFix(this), this);
        this.getServer().getPluginManager().registerEvents(new AntiAnvil(this), this);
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
        this.getServer().getPluginManager().registerEvents(new OldPVP(this), this);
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

        sidebar = new SidebarService(this);
        this.getServer().getPluginManager().registerEvents(sidebar, this);
        sidebar.start();

        teamManager = new TeamManager(this);
        teamMenu = new TeamMenu(this);
        this.getServer().getPluginManager().registerEvents(teamManager, this);
        this.getServer().getPluginManager().registerEvents(teamMenu, this);
        teamManager.registerRunnable();

        deathmatchBlockDespawn = new DeathmatchBlockDespawn(this);
        this.getServer().getPluginManager().registerEvents(deathmatchBlockDespawn, this);
        worldBorderDamage = new WorldBorderDamage(this);
        worldBorderDamage.registerRunnable();

        GreatUHCCommand greatUHCCommand = new GreatUHCCommand(this);
        this.getCommand("greatuhc").setExecutor(greatUHCCommand);
        this.getCommand("greatuhc").setTabCompleter(greatUHCCommand);
        this.getCommand("uhcrecipes").setExecutor(new RecipesCommand(this));
        this.getCommand("uhcstart").setExecutor(greatUHCCommand);
        RatingCommand ratingCommand = new RatingCommand(this);
        this.getCommand("uhcrating").setExecutor(ratingCommand);
        this.getCommand("uhcrating").setTabCompleter(ratingCommand);
        UHCTopCommand topCommand = new UHCTopCommand(this);
        this.getCommand("uhctop").setExecutor(topCommand);
        this.getCommand("uhctop").setTabCompleter(topCommand);
        TeamCommand teamCommand = new TeamCommand(this);
        this.getCommand("uhcteam").setExecutor(teamCommand);
        this.getCommand("uhcteam").setTabCompleter(teamCommand);
        this.getCommand("uhcteamchat").setExecutor(teamCommand);

        new Placeholders(this).register();

        new BukkitRunnable() {
            public void run() {
                Crafts.registerCrafts(); // need to wait a few ticks because this needs to run AFTER other plugins initialize
                craftNotifications.initializeCraftLists();
                craftLimiter.init();
                console(Level.INFO, i18n.trText("console.crafts_ready"));
            }
        }.runTaskLater(this, 10L);

        Bukkit.getScheduler().runTaskTimer(this, this::saveAll, 2400L, 2400L);

        this.console(Level.INFO, i18n.trText("console.ready"));
    }

    @Override
    public void onDisable() {
        if (sidebar != null) {
            sidebar.clearAll();
        }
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
            console(Level.WARNING, i18n.trText("console.ratings_already_present"));
            return;
        }
        File migrated = new File(getDataFolder(), "ratings.yml.migrated");
        if (legacy.renameTo(migrated)) {
            console(Level.INFO, i18n.trText("console.ratings_imported", imported));
        } else {
            console(Level.WARNING, i18n.trText("console.ratings_imported_no_rename", imported));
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
        if (sidebar != null) {
            sidebar.reloadFromConfig();
        }
        if (teamManager != null) {
            teamManager.onReload();
        }
        // Rewrites the files for the next start; the loaded worlds keep their registries until then.
        // Never touch the datapack selection here: Datapack#setEnabled triggers a resource reload.
        WorldgenPack.apply(this, false);
    }

}
