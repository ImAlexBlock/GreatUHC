package io.github.greatericontop.greatuhc.i18n;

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
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/**
 * Server-wide message catalogue. The language comes from the config, never from the client locale.
 *
 * <p>Language files use flat dotted keys with MiniMessage values. Missing keys fall back to the bundled
 * {@code en_US} file, then to the key itself.
 */
public class I18n {

    public static final List<String> LANGUAGES = List.of("zh_CN", "en_US");
    public static final String FALLBACK_LANGUAGE = "en_US";

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final GreatUHCMain plugin;
    private YamlConfiguration messages = new YamlConfiguration();
    private YamlConfiguration bundled = new YamlConfiguration();
    private final Set<String> reported = new HashSet<>();
    private String language = FALLBACK_LANGUAGE;

    public I18n(GreatUHCMain plugin) {
        this.plugin = plugin;
    }

    public String getLanguage() {
        return language;
    }

    /** Copies the bundled language files into the data folder and loads the configured language. */
    public void load() {
        messages = new YamlConfiguration();
        bundled = new YamlConfiguration();
        for (String code : LANGUAGES) {
            File target = new File(plugin.getDataFolder(), "lang/" + code + ".yml");
            if (!target.isFile()) {
                plugin.saveResource("lang/" + code + ".yml", false);
            } else if (jarVersion(code) > installedVersion(target)) {
                replaceWithBundled(target, code);
            }
            mergeBundled(target, code);
        }
        bundled = readFromJar(FALLBACK_LANGUAGE);

        String configured = plugin.getConfig().getString("language", "zh_CN");
        if (configured == null || !LANGUAGES.contains(configured)) {
            plugin.console(Level.WARNING, consoleText("console.language_unknown", configured, FALLBACK_LANGUAGE));
            configured = FALLBACK_LANGUAGE;
        }
        language = configured;
        File file = new File(plugin.getDataFolder(), "lang/" + language + ".yml");
        if (file.isFile()) {
            messages = read(file);
        }
        plugin.console(Level.INFO, consoleText("console.language_loaded", language, messages.getKeys(true).size()));
    }

    private int jarVersion(String code) {
        return readFromJar(code).getInt("lang_version", 0);
    }

    private int installedVersion(File file) {
        return read(file).getInt("lang_version", 0);
    }

    /**
     * A new plugin version ships new message text, so the installed file is replaced by the bundled one.
     * The operator's file is kept next to it as {@code <language>.yml.bak}.
     */
    private void replaceWithBundled(File target, String code) {
        File backup = new File(target.getParentFile(), code + ".yml.bak");
        try {
            Files.copy(target.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            String message = consoleText("console.language_save_failed", backup.getName());
            plugin.console(Level.WARNING, message);
            plugin.getLogger().log(Level.WARNING, message, e);
            return;
        }
        plugin.saveResource("lang/" + code + ".yml", true);
    }

    /**
     * Adds keys a newer plugin version introduced to an already installed language file, so an upgrade
     * never leaves the server on English fallbacks. Values the operator already edited are kept.
     */
    private void mergeBundled(File target, String code) {
        YamlConfiguration jar = readFromJar(code);
        if (jar.getKeys(true).isEmpty()) {
            return;
        }
        YamlConfiguration installed = read(target);
        boolean changed = false;
        for (String key : jar.getKeys(true)) {
            if (jar.isConfigurationSection(key) || installed.contains(key)) {
                continue;
            }
            installed.set(key, jar.get(key));
            changed = true;
        }
        if (!changed) {
            return;
        }
        try {
            installed.save(target);
        } catch (IOException e) {
            String message = consoleText("console.language_save_failed", target.getName());
            plugin.console(Level.WARNING, message);
            plugin.getLogger().log(Level.WARNING, message, e);
        }
    }

    /** Console text without the missing-key warning, so reporting a missing key cannot recurse. */
    private String consoleText(String key, Object... args) {
        Object value = messages.get(key);
        if (value == null) {
            value = bundled.get(key);
        }
        if (value == null) {
            return key;
        }
        String text = String.valueOf(value);
        if (args.length > 0) {
            text = String.format(text, args);
        }
        return LEGACY.serialize(MINI.deserialize(text));
    }

    private YamlConfiguration readFromJar(String code) {
        java.io.InputStream stream = plugin.getResource("lang/" + code + ".yml");
        if (stream == null) {
            return new YamlConfiguration();
        }
        try (java.io.InputStream in = stream) {
            return YamlConfiguration.loadConfiguration(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            String message = consoleText("console.language_read_failed", code);
            plugin.console(Level.WARNING, message);
            plugin.getLogger().log(Level.WARNING, message, e);
            return new YamlConfiguration();
        }
    }

    private YamlConfiguration read(File file) {
        return YamlConfiguration.loadConfiguration(file);
    }

    private Object rawObject(String key) {
        // Dotted keys are loaded as nested sections, so MemorySection#get resolves the path.
        Object value = messages.get(key);
        if (value == null) {
            value = bundled.get(key);
        }
        if (value == null) {
            if (reported.add(key)) {
                plugin.console(Level.WARNING, consoleText("console.key_missing", key));
            }
            return key;
        }
        return value;
    }

    private String raw(String key) {
        return String.valueOf(rawObject(key));
    }

    /** Translated list, for item lore. A scalar value becomes a one-line list. */
    public List<Component> trList(String key) {
        Object value = rawObject(key);
        if (value instanceof List<?> list) {
            return list.stream().map(item -> MINI.deserialize(String.valueOf(item))).toList();
        }
        return List.of(MINI.deserialize(String.valueOf(value)));
    }

    /** Wraps a legacy section-code string (rating colours, config messages) as a component. */
    public static Component legacy(String text) {
        return LEGACY.deserialize(text == null ? "" : text);
    }

    /**
     * Item name plus a grey hint, never italic. The hint key carries its own colour and brackets,
     * so the format of every interaction item lives here.
     */
    public Component itemName(String nameKey, String hintKey) {
        return tr(nameKey).decoration(TextDecoration.ITALIC, false)
                .append(Component.space())
                .append(tr(hintKey).decoration(TextDecoration.ITALIC, false));
    }

    /** Translated MiniMessage component. Arguments fill the {@code %s} placeholders. */
    public Component tr(String key, Object... args) {
        String value = format(key, args);
        try {
            return MINI.deserialize(value);
        } catch (RuntimeException e) {
            // A hand-edited language file may contain section codes; render them instead of failing the caller.
            return LEGACY.deserialize(value);
        }
    }

    /** Translated message as a legacy section string, for bossbar/board/PlaceholderAPI consumers. */
    public String trPlain(String key, Object... args) {
        return LEGACY.serialize(tr(key, args));
    }

    /** Translated message as a legacy section string. Use when an argument already carries section codes. */
    public String trLegacy(String key, Object... args) {
        return format(key, false, args);
    }

    private static final java.util.regex.Pattern SECTION_CODE =
            java.util.regex.Pattern.compile("\u00a7[0-9a-fk-orx]");

    private String format(String key, Object... args) {
        return format(key, true, args);
    }

    /**
     * @param stripCodes MiniMessage rejects section codes inside its input, so arguments are cleaned first.
     *                   The {@code trLegacy} path keeps them, because the whole string is parsed as legacy.
     */
    private String format(String key, boolean stripCodes, Object... args) {
        String value = raw(key);
        if (args.length == 0) {
            return value;
        }
        Object[] cleaned = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            String text = String.valueOf(args[i]);
            cleaned[i] = stripCodes ? SECTION_CODE.matcher(text).replaceAll("") : text;
        }
        return String.format(value, cleaned);
    }

    /** Raw MiniMessage source, for code that needs to compose components itself. */
    public String trRaw(String key, Object... args) {
        String value = raw(key);
        if (args.length > 0) {
            value = String.format(value, args);
        }
        return value;
    }

    /** Translated plain text with no colour codes, for item names and book text. */
    public String trText(String key, Object... args) {
        return LEGACY.serialize(MINI.deserialize(trRaw(key, args)));
    }
}
