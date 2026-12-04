package io.github.greatericontop.greatuhc.worldgen;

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

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.papermc.paper.datapack.Datapack;
import io.papermc.paper.datapack.DatapackManager;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Writes a datapack that overrides the overworld worldgen registries before the worlds load.
 *
 * <p>paper-api has no API for noise settings, density functions, carvers or ore placement. The only
 * exact way to reproduce those values is to override the data-driven registries, so this class
 * generates the JSON files from the server's own vanilla data plus the user's {@code worldgen.yml}.
 * Reading the vanilla file instead of shipping a copy keeps the generated schema in sync with the
 * running server: 1.21.x and 26.3+ differ in paths, codec shape and density function keys.
 */
public final class WorldgenPack {

    /** Folder name under {@code <world>/datapacks/}. */
    private static final String PACK_DIR_NAME = "greatuhc-worldgen";
    private static final String MARKER = "GreatUHC world generation";
    /** Vanilla keeps the last 24 layers solid with this gradient span. */
    private static final int VANILLA_SOLID_LAYERS = 24;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final YamlConfiguration cfg;
    private final Path packDir;
    /** The live pack of the previous start, read for its vertical range; {@code null} when absent. */
    private final Path previousPackDir;
    private final Base base;
    private final Logger log;

    private boolean newOps;
    private String carverDir;
    private String featureDir;
    private int written;
    private int effectiveMinY;
    private int effectiveHeight;

    private WorldgenPack(YamlConfiguration cfg, Path packDir, Path previousPackDir, Base base, Logger log) {
        this.cfg = cfg;
        this.packDir = packDir;
        this.previousPackDir = previousPackDir;
        this.base = base;
        this.log = log;
    }

    /** Reads a vanilla resource from the running server, or from a directory in tests. */
    @FunctionalInterface
    public interface Base {
        InputStream open(String path) throws IOException;

        default boolean exists(String path) {
            try (InputStream in = open(path)) {
                return true;
            } catch (IOException e) {
                return false;
            }
        }
    }

    /**
     * Called from {@code onLoad()} before the level loader reads {@code <world>/datapacks/}, and
     * from {@code doReload()} which runs after the worlds load.
     *
     * @param updateSelection true while no worlds exist yet: enable or disable the pack through
     *                        DatapackManager (that call triggers a resource reload otherwise)
     */
    public static void apply(JavaPlugin plugin, boolean updateSelection) {
        try {
            File file = new File(plugin.getDataFolder(), "worldgen.yml");
            if (!file.isFile()) {
                plugin.getDataFolder().mkdirs();
                plugin.saveResource("worldgen.yml", false);
            }
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
            Path packDir = resolveWorldDir(plugin, cfg).resolve("datapacks").resolve(PACK_DIR_NAME);

            if (!cfg.getBoolean("enabled", true)) {
                if (updateSelection && Files.exists(packDir)) {
                    if (!isOurPack(packDir)) {
                        plugin.getLogger().warning("Refusing to delete " + packDir + ": it was not generated by GreatUHC");
                        return;
                    }
                    disable(plugin);
                    deleteRecursively(packDir);
                    plugin.getLogger().info("Worldgen datapack disabled; removed " + packDir);
                } else if (!updateSelection && Files.exists(packDir)) {
                    plugin.getLogger().info("Worldgen datapack disabled; it will be removed on the next restart");
                }
                return;
            }

            Path staging = packDir.resolveSibling("." + PACK_DIR_NAME + ".tmp");
            int files;
            try {
                deleteRecursively(staging);
                files = write(cfg, staging, packDir, new ServerJarBase(), plugin.getLogger());
                install(staging, packDir);
            } catch (Exception e) {
                try {
                    deleteRecursively(staging);
                } catch (IOException suppressed) {
                    e.addSuppressed(suppressed);
                }
                throw e;
            }
            plugin.getLogger().info("Generated worldgen datapack at " + packDir + " (" + files + " files)");
            if (updateSelection) {
                enable(plugin);
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE,
                    "World generation was left unchanged: could not generate worldgen.yml's datapack", e);
        }
    }

    /** Replaces the live pack with the fully written staging copy, restoring it if the swap fails. */
    private static void install(Path staging, Path packDir) throws IOException {
        if (Files.exists(packDir) && !isOurPack(packDir)) {
            throw new IOException("Refusing to overwrite " + packDir + ": it was not generated by GreatUHC");
        }
        Path parent = packDir.getParent();
        Files.createDirectories(parent);
        Path backup = packDir.resolveSibling("." + PACK_DIR_NAME + ".old");
        deleteRecursively(backup);
        boolean hadLive = Files.exists(packDir);
        if (hadLive) {
            Files.move(packDir, backup);
        }
        try {
            Files.move(staging, packDir);
        } catch (IOException | RuntimeException e) {
            if (hadLive && !Files.exists(packDir) && Files.exists(backup)) {
                try {
                    Files.move(backup, packDir);
                } catch (IOException restoreFailure) {
                    e.addSuppressed(restoreFailure);
                }
            }
            throw e;
        }
        deleteRecursively(backup);
    }

    private static void disable(JavaPlugin plugin) {
        try {
            DatapackManager manager = plugin.getServer().getDatapackManager();
            manager.refreshPacks();
            Datapack target = findPack(manager);
            if (target != null && target.isEnabled()) {
                target.setEnabled(false);
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not disable the generated datapack; delete " + PACK_DIR_NAME + " manually", e);
        }
    }

    /**
     * Pack discovery runs before {@code onLoad}, so a freshly written folder is only "available".
     * Enabling it through the Paper API makes it apply to this start instead of the next one.
     */
    private static void enable(JavaPlugin plugin) {
        try {
            DatapackManager manager = plugin.getServer().getDatapackManager();
            manager.refreshPacks();
            Datapack target = findPack(manager);
            if (target == null) {
                plugin.getLogger().warning("Generated datapack was not discovered; it will apply after the next restart");
                return;
            }
            if (!target.isEnabled()) {
                target.setEnabled(true);
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not enable the generated datapack for this start; restart to apply it", e);
        }
    }

    private static Datapack findPack(DatapackManager manager) {
        Datapack target = manager.getPack(PACK_DIR_NAME);
        if (target != null) {
            return target;
        }
        for (Datapack pack : manager.getPacks()) {
            if (pack.getName().equals(PACK_DIR_NAME) || pack.getName().endsWith("/" + PACK_DIR_NAME)) {
                return pack;
            }
        }
        return null;
    }

    /**
     * Generates every override file. Package-private so a test harness can feed a downloaded
     * vanilla data directory instead of the running server jar.
     */
    static int write(YamlConfiguration cfg, Path packDir, Path previousPackDir, Base base, Logger log)
            throws IOException {
        WorldgenPack pack = new WorldgenPack(cfg, packDir, previousPackDir, base, log);
        pack.generate();
        return pack.written;
    }

    private void generate() throws IOException {
        validateVertical();
        resolveVertical();
        preparePackDir();

        JsonObject version = readJson("version.json");
        newOps = readJson("data/minecraft/worldgen/density_function/overworld/ridges_folded.json").has("left");
        carverDir = base.exists("data/minecraft/worldgen/carver/cave.json") ? "carver" : "configured_carver";
        featureDir = base.exists("data/minecraft/worldgen/feature/ore_diamond_small.json") ? "feature" : "configured_feature";

        int vanillaMinY = readJson(vanillaPath("dimension_type", "minecraft:overworld")).get("min_y").getAsInt();

        writeMeta(formats(version));
        patchDimensionType();
        patchNoiseSettings(vanillaMinY);
        patchDensityFunctions();
        patchCarvers();
        patchFeatures();
        patchPlacedFeatures();
    }

    // ---------------------------------------------------------------------------------------------
    // Vertical range

    private void validateVertical() {
        int minY = cfg.getInt("vertical.min_y", -32);
        int height = cfg.getInt("vertical.height", 352);
        int logical = cfg.getInt("vertical.logical_height", height);
        if (minY % 16 != 0 || height % 16 != 0 || height < 16) {
            throw new IllegalArgumentException("vertical.min_y and vertical.height must be multiples of 16 (min_y="
                    + minY + ", height=" + height + ")");
        }
        if (logical <= 0 || logical > height) {
            throw new IllegalArgumentException("vertical.logical_height must be between 1 and vertical.height");
        }
        if (minY < -2032) {
            throw new IllegalArgumentException("vertical.min_y must not be lower than -2032");
        }
        if (minY + height > 2032) {
            throw new IllegalArgumentException("vertical.min_y + vertical.height must not exceed 2032");
        }
        int layers = cfg.getInt("vertical.solid_bottom_layers", VANILLA_SOLID_LAYERS);
        if (layers < 0 || layers > height) {
            throw new IllegalArgumentException("vertical.solid_bottom_layers must be between 0 and vertical.height");
        }
    }

    /**
     * Picks the vertical range the pack writes: the union of the configured range, the range of the pack
     * generated last start, and the range of the chunks already saved in the world. Shrinking or moving
     * the range under saved chunks makes their stored light unreadable, so the range may only grow.
     */
    private void resolveVertical() {
        int minY = cfg.getInt("vertical.min_y", -32);
        int height = cfg.getInt("vertical.height", 352);
        int[] previous = readPreviousVertical();
        int[] saved = RegionProbe.sectionRange(packDir.getParent().getParent(), log);
        int[] savedVertical = saved == null ? null : new int[]{saved[0] * 16, (saved[1] + 1) * 16};
        int[] merged = mergeVertical(minY, height, previous, savedVertical);
        effectiveMinY = merged[0];
        effectiveHeight = merged[1];
        if (effectiveMinY == minY && effectiveHeight == height) {
            return;
        }
        String cause = savedVertical != null
                ? "chunks saved in " + packDir.getParent().getParent() + " span y="
                        + savedVertical[0] + ".." + (savedVertical[1] - 1)
                : "the previous start used min_y=" + previous[0] + ", height=" + previous[1];
        log.warning("Using min_y=" + effectiveMinY + ", height=" + effectiveHeight
                + " because " + cause + "; the configured min_y=" + minY + ", height=" + height
                + " needs a fresh world. Delete the world folder to apply it.");
    }

    /** Union of the configured, previous and saved ranges, aligned to whole sections and within world limits. */
    static int[] mergeVertical(int minY, int height, int[] previous, int[] saved) {
        int low = minY;
        int high = minY + height;
        if (previous != null) {
            low = Math.min(low, previous[0]);
            high = Math.max(high, previous[0] + previous[1]);
        }
        if (saved != null) {
            low = Math.min(low, saved[0]);
            high = Math.max(high, saved[1]);
        }
        low = Math.max(low, -2032);
        high = Math.min(high, 2032);
        low = Math.floorDiv(low, 16) * 16;
        high = Math.ceilDiv(high, 16) * 16;
        return new int[]{low, high - low};
    }

    private int[] readPreviousVertical() {
        if (previousPackDir == null) {
            return null;
        }
        Path file = previousPackDir.resolve(vanillaPath("dimension_type", "minecraft:overworld"));
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            if (!root.has("min_y") || !root.has("height")) {
                return null;
            }
            return new int[]{root.get("min_y").getAsInt(), root.get("height").getAsInt()};
        } catch (IOException | RuntimeException e) {
            log.warning("Could not read the previous vertical range from " + file + ": " + e.getMessage());
            return null;
        }
    }

    private void patchDimensionType() throws IOException {
        String rel = vanillaPath("dimension_type", "minecraft:overworld");
        JsonObject root = readJson(rel);

        int configuredHeight = cfg.getInt("vertical.height", 352);
        int logical = cfg.getInt("vertical.logical_height", configuredHeight);
        if (logical == configuredHeight) {
            // The default is "logical equals the full height"; keep that relation when the range grows.
            logical = effectiveHeight;
        }
        root.addProperty("min_y", effectiveMinY);
        root.addProperty("height", effectiveHeight);
        root.addProperty("logical_height", logical);
        write(rel, root);
    }

    private void patchNoiseSettings(int vanillaMinY) throws IOException {
        String rel = vanillaPath("noise_settings", "minecraft:overworld");
        JsonObject root = readJson(rel);
        JsonObject noise = root.getAsJsonObject("noise");
        int minY = effectiveMinY;
        int height = effectiveHeight;
        noise.addProperty("min_y", minY);
        noise.addProperty("height", height);

        JsonObject router = root.getAsJsonObject("noise_router");
        JsonElement finalDensity = router.get("final_density");
        int patched;
        if (finalDensity.isJsonPrimitive()) {
            // 26.3: the router references a separate density function file.
            String densityRel = densityFunctionPath(finalDensity.getAsString());
            JsonObject density = readJson(densityRel);
            patched = patchBottomGradient(density, vanillaMinY, minY);
            write(densityRel, density);
        } else {
            patched = patchBottomGradient(finalDensity, vanillaMinY, minY);
        }
        if (patched == 0 && cfg.getInt("vertical.solid_bottom_layers", VANILLA_SOLID_LAYERS) > 0) {
            log.warning("No bottom gradient found for noise settings " + NOISE_SETTINGS_ID + "; the world floor is not solidified");
        }
        write(rel, root);
    }

    private static final String NOISE_SETTINGS_ID = "minecraft:overworld";

    /**
     * The gradient is the term that keeps the bottom layers solid. Vanilla anchors it at
     * (old min_y, old min_y + 24); moving min_y without moving it leaves the new floor hollow.
     * Returns the number of patched nodes.
     */
    private int patchBottomGradient(JsonElement tree, int vanillaMinY, int newMinY) {
        int newLayers = cfg.getInt("vertical.solid_bottom_layers", VANILLA_SOLID_LAYERS);
        int oldTo = vanillaMinY + VANILLA_SOLID_LAYERS;
        if (newLayers == 0) {
            return 0;
        }
        int[] count = {0};
        walk(tree, node -> {
            String type = str(node, "type");
            if ("minecraft:gradient".equals(type) && "y".equals(str(node, "axis"))
                    && intOr(node, "from_coordinate", Integer.MIN_VALUE) == vanillaMinY
                    && intOr(node, "to_coordinate", Integer.MIN_VALUE) == oldTo) {
                node.addProperty("from_coordinate", newMinY);
                node.addProperty("to_coordinate", newMinY + newLayers);
                count[0]++;
            } else if ("minecraft:y_clamped_gradient".equals(type)
                    && intOr(node, "from_y", Integer.MIN_VALUE) == vanillaMinY
                    && intOr(node, "to_y", Integer.MIN_VALUE) == oldTo) {
                node.addProperty("from_y", newMinY);
                node.addProperty("to_y", newMinY + newLayers);
                count[0]++;
            }
        });
        return count[0];
    }

    // ---------------------------------------------------------------------------------------------
    // Density functions

    private void patchDensityFunctions() throws IOException {
        if (cfg.getBoolean("terrain.remove_oceans", true)) {
            JsonObject continents = readDensity("minecraft:overworld/continents");
            JsonObject offset = binary("minecraft:add",
                    number(cfg.getDouble("terrain.continentalness_offset", 0.15)), continents);
            JsonObject clamped = binary("minecraft:max",
                    number(cfg.getDouble("terrain.continentalness_floor", 0.25)), offset);
            write(densityFunctionPath("minecraft:overworld/continents"), clamped);
        }

        double ridgeScale = cfg.getDouble("terrain.ridge_scale", 0.35);
        if (ridgeScale != 1.0) {
            JsonObject ridges = readDensity("minecraft:overworld/ridges");
            write(densityFunctionPath("minecraft:overworld/ridges"),
                    binary("minecraft:mul", number(ridgeScale), ridges));
        }

        double foldFloor = cfg.getDouble("terrain.ridge_fold_floor", -0.85);
        if (foldFloor > -1.0) {
            JsonObject folded = readDensity("minecraft:overworld/ridges_folded");
            write(densityFunctionPath("minecraft:overworld/ridges_folded"),
                    binary("minecraft:max", number(foldFloor), folded));
        }

        int noodleMinY = cfg.getInt("caves.noodle_min_y", -30);
        JsonObject noodle = readDensity("minecraft:overworld/caves/noodle");
        int[] noodlePatches = {0};
        walk(noodle, node -> {
            if ("minecraft:range_choice".equals(str(node, "type"))
                    && intOr(node, "min_inclusive", Integer.MIN_VALUE) == -60) {
                node.addProperty("min_inclusive", (double) noodleMinY);
                noodlePatches[0]++;
            }
        });
        if (noodlePatches[0] == 0) {
            log.warning("No -60 range_choice found in the noodle cave density function; caves.noodle_min_y is inactive");
        }
        write(densityFunctionPath("minecraft:overworld/caves/noodle"), noodle);

        int spaghettiMinY = cfg.getInt("caves.spaghetti_2d_min_y", -32);
        JsonObject spaghetti = readDensity("minecraft:overworld/caves/spaghetti_2d");
        int[] spaghettiPatches = {0};
        walk(spaghetti, node -> {
            String type = str(node, "type");
            if ("minecraft:gradient".equals(type) && "y".equals(str(node, "axis"))
                    && intOr(node, "from_coordinate", Integer.MIN_VALUE) == -64) {
                node.addProperty("from_coordinate", spaghettiMinY);
                spaghettiPatches[0]++;
            } else if ("minecraft:y_clamped_gradient".equals(type)
                    && intOr(node, "from_y", Integer.MIN_VALUE) == -64) {
                node.addProperty("from_y", spaghettiMinY);
                spaghettiPatches[0]++;
            }
        });
        if (spaghettiPatches[0] == 0) {
            log.warning("No -64 gradient found in the spaghetti cave density function; caves.spaghetti_2d_min_y is inactive");
        }
        write(densityFunctionPath("minecraft:overworld/caves/spaghetti_2d"), spaghetti);
    }

    private JsonObject readDensity(String id) throws IOException {
        return readJson(densityFunctionPath(id));
    }

    // ---------------------------------------------------------------------------------------------
    // Carvers, features, placed features

    private void patchCarvers() throws IOException {
        ConfigurationSection section = cfg.getConfigurationSection("carvers");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            if (!section.isDouble(key) && !section.isInt(key)) {
                log.warning("Carver '" + key + "' needs a probability number; skipped");
                continue;
            }
            String rel = vanillaPath(carverDir, key);
            JsonObject root = readJsonOrNull(rel);
            if (root == null) {
                log.warning("Unknown carver '" + key + "'; skipped");
                continue;
            }
            JsonObject payload = payload(root);
            if (!payload.has("probability")) {
                log.warning("Carver '" + key + "' has no probability field; skipped");
                continue;
            }
            payload.addProperty("probability", section.getDouble(key));
            write(rel, root);
        }
    }

    private void patchFeatures() throws IOException {
        ConfigurationSection section = cfg.getConfigurationSection("features");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection values = section.getConfigurationSection(key);
            if (values == null) {
                log.warning("Configured feature '" + key + "' needs size/discard_chance; skipped");
                continue;
            }
            String rel = vanillaPath(featureDir, key);
            JsonObject root = readJsonOrNull(rel);
            if (root == null) {
                log.warning("Unknown configured feature '" + key + "'; skipped");
                continue;
            }
            JsonObject payload = payload(root);
            boolean changed = false;
            if (values.isInt("size") && payload.has("size")) {
                payload.addProperty("size", values.getInt("size"));
                changed = true;
            }
            if ((values.isDouble("discard_chance") || values.isInt("discard_chance"))
                    && payload.has("discard_chance_on_air_exposure")) {
                payload.addProperty("discard_chance_on_air_exposure", values.getDouble("discard_chance"));
                changed = true;
            }
            if (changed) {
                write(rel, root);
            }
        }
    }

    private void patchPlacedFeatures() throws IOException {
        ConfigurationSection section = cfg.getConfigurationSection("placed_features");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection values = section.getConfigurationSection(key);
            if (values == null) {
                continue;
            }
            String rel = vanillaPath("placed_feature", key);
            JsonObject root = readJsonOrNull(rel);
            if (root == null) {
                log.warning("Unknown placed feature '" + key + "'; skipped");
                continue;
            }
            JsonObject height = buildHeight(values.getConfigurationSection("height"));
            JsonArray placement = root.getAsJsonArray("placement");
            for (JsonElement element : placement) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject step = element.getAsJsonObject();
                String type = str(step, "type");
                if ("minecraft:count".equals(type) && values.isInt("count")) {
                    step.addProperty("count", values.getInt("count"));
                } else if ("minecraft:rarity_filter".equals(type) && values.isInt("rarity")) {
                    step.addProperty("chance", values.getInt("rarity"));
                } else if ("minecraft:height_range".equals(type) && height != null) {
                    step.add("height", height);
                }
            }
            write(rel, root);
        }
    }

    private JsonObject buildHeight(ConfigurationSection section) {
        if (section == null) {
            return null;
        }
        JsonObject height = new JsonObject();
        String type = section.getString("type", "trapezoid");
        height.addProperty("type", type.contains(":") ? type : "minecraft:" + type);
        JsonObject min = reference(section.getConfigurationSection("min"));
        JsonObject max = reference(section.getConfigurationSection("max"));
        if (min == null || max == null) {
            log.warning("placed feature height needs both 'min' and 'max' (absolute or above_bottom); skipped");
            return null;
        }
        height.add("min_inclusive", min);
        height.add("max_inclusive", max);
        return height;
    }

    private JsonObject reference(ConfigurationSection section) {
        if (section == null) {
            return null;
        }
        for (String key : section.getKeys(false)) {
            if (("absolute".equals(key) || "above_bottom".equals(key)) && section.isInt(key)) {
                JsonObject out = new JsonObject();
                out.addProperty(key, section.getInt(key));
                return out;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // Pack scaffolding

    private void preparePackDir() throws IOException {
        if (Files.exists(packDir) && !isOurPack(packDir)) {
            throw new IOException("Refusing to overwrite " + packDir + ": it was not generated by GreatUHC");
        }
        deleteRecursively(packDir);
        Files.createDirectories(packDir);
    }

    private void writeMeta(Formats format) throws IOException {
        JsonObject pack = new JsonObject();
        pack.addProperty("description", MARKER);
        pack.addProperty("pack_format", format.major());
        if (format.major() > 81) {
            // 1.21.9+ (pack format above 81) requires this pair; older formats must not include it.
            pack.add("min_format", format.toJson());
            pack.add("max_format", format.toJson());
        }
        JsonObject root = new JsonObject();
        root.add("pack", pack);
        write("pack.mcmeta", root);
    }

    private record Formats(int major, int minor) {
        JsonArray toJson() {
            JsonArray array = new JsonArray();
            array.add(major);
            array.add(minor);
            return array;
        }
    }

    private static Formats formats(JsonObject version) {
        if (version.has("data_pack_version")) {
            return new Formats(version.get("data_pack_version").getAsInt(),
                    version.has("data_pack_version_minor") ? version.get("data_pack_version_minor").getAsInt() : 0);
        }
        JsonObject packVersion = version.getAsJsonObject("pack_version");
        return new Formats(packVersion.get("data_major").getAsInt(),
                packVersion.has("data_minor") ? packVersion.get("data_minor").getAsInt() : 0);
    }

    // ---------------------------------------------------------------------------------------------
    // Paths and resources

    private static Path resolveWorldDir(JavaPlugin plugin, YamlConfiguration cfg) {
        String name = cfg.getString("world", "");
        if (name == null || name.isBlank()) {
            name = levelName();
        }
        Path container = plugin.getServer().getWorldContainer().toPath().toAbsolutePath().normalize();
        Path dir = container.resolve(name).normalize();
        if (!dir.startsWith(container)) {
            throw new IllegalArgumentException("worldgen.yml 'world' must be a folder inside the world container: " + name);
        }
        // The world itself may be a symlink (admin choice), but the datapacks folder below it must not
        // resolve to somewhere else: writes and deletions must stay inside the world folder.
        Path existing = dir;
        while (existing != null && !Files.exists(existing)) {
            existing = existing.getParent();
        }
        Path datapacks = dir.resolve("datapacks");
        if (existing != null && Files.exists(datapacks)) {
            try {
                if (!datapacks.toRealPath().startsWith(existing.toRealPath())) {
                    throw new IllegalArgumentException("worldgen.yml 'world' resolves its datapacks folder outside "
                            + "the world folder (symlink): " + datapacks);
                }
            } catch (IOException e) {
                throw new IllegalArgumentException("Could not resolve the world folder: " + dir, e);
            }
        }
        return dir;
    }

    private static String levelName() {
        Properties properties = new Properties();
        File file = new File("server.properties");
        if (file.isFile()) {
            try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                properties.load(reader);
            } catch (IOException ignored) {
                // fall through to the vanilla default
            }
        }
        return properties.getProperty("level-name", "world");
    }

    private static boolean isOurPack(Path dir) {
        Path meta = dir.resolve("pack.mcmeta");
        if (!Files.isRegularFile(meta)) {
            return false;
        }
        try {
            return Files.readString(meta, StandardCharsets.UTF_8).contains(MARKER);
        } catch (IOException e) {
            return false;
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    /** {@code data/minecraft/worldgen/<type>/<name>.json}; only vanilla entries are overridable. */
    private static String vanillaPath(String type, String id) {
        Namespaced key = Namespaced.parse(id);
        if (!"minecraft".equals(key.namespace())) {
            throw new IllegalArgumentException("Only minecraft: entries can be overridden: " + id);
        }
        // dimension_type sits next to worldgen/, everything else is inside it.
        String dir = "dimension_type".equals(type) ? "data/minecraft/dimension_type" : "data/minecraft/worldgen/" + type;
        return safe(dir + "/" + key.path() + ".json");
    }

    /** {@code data/minecraft/worldgen/density_function/overworld/continents.json}. */
    private static String densityFunctionPath(String id) {
        Namespaced key = Namespaced.parse(id);
        return safe("data/" + key.namespace() + "/worldgen/density_function/" + key.path() + ".json");
    }

    private static String safe(String path) {
        if (path.contains("..") || path.contains("\\") || path.startsWith("/")) {
            throw new IllegalArgumentException("Invalid worldgen id: " + path);
        }
        return path;
    }

    private JsonObject readJson(String path) throws IOException {
        try (InputStream in = base.open(path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (UncheckedIOException e) {
            throw new IOException("Missing or invalid vanilla worldgen data: " + path, e);
        }
    }

    private JsonObject readJsonOrNull(String path) {
        if (!base.exists(path)) {
            return null;
        }
        try {
            return readJson(path);
        } catch (IOException e) {
            log.warning("Could not read " + path + ": " + e.getMessage());
            return null;
        }
    }

    private void write(String path, JsonElement json) throws IOException {
        Path out = packDir.resolve(safe(path)).normalize();
        if (!out.startsWith(packDir)) {
            throw new IOException("Refusing to write outside the datapack: " + path);
        }
        Files.createDirectories(out.getParent());
        Files.writeString(out, GSON.toJson(json), StandardCharsets.UTF_8);
        written++;
    }

    // ---------------------------------------------------------------------------------------------
    // JSON helpers

    private JsonObject binary(String type, JsonElement left, JsonElement right) {
        JsonObject out = new JsonObject();
        out.addProperty("type", type);
        if (newOps) {
            out.add("left", left);
            out.add("right", right);
        } else {
            out.add("argument1", left);
            out.add("argument2", right);
        }
        return out;
    }

    private static JsonElement number(double value) {
        return new JsonPrimitive(value);
    }

    /** Carvers and features use a {@code config} wrapper before 26.3 and a flat object after it. */
    private static JsonObject payload(JsonObject root) {
        JsonElement config = root.get("config");
        return config != null && config.isJsonObject() ? config.getAsJsonObject() : root;
    }

    private static void walk(JsonElement element, Consumer<JsonObject> visitor) {
        if (element == null) {
            return;
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            visitor.accept(object);
            for (var entry : object.entrySet()) {
                walk(entry.getValue(), visitor);
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                walk(child, visitor);
            }
        }
    }

    private static String str(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static int intOr(JsonObject object, String key, int fallback) {
        JsonElement value = object.get(key);
        try {
            return value != null && value.isJsonPrimitive() ? value.getAsInt() : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private record Namespaced(String namespace, String path) {
        static Namespaced parse(String id) {
            int split = id.indexOf(':');
            if (split < 0) {
                return new Namespaced("minecraft", id);
            }
            return new Namespaced(id.substring(0, split), id.substring(split + 1));
        }
    }

    /** Reads vanilla data from the running server jar. */
    private static final class ServerJarBase implements Base {
        private final Class<?> server;

        private ServerJarBase() throws ClassNotFoundException {
            this.server = Class.forName("net.minecraft.server.MinecraftServer");
        }

        @Override
        public InputStream open(String path) throws IOException {
            InputStream in = server.getResourceAsStream("/" + path);
            if (in == null) {
                throw new IOException("Not found in the server jar: " + path);
            }
            return in;
        }
    }
}
