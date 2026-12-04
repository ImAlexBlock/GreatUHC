# Repository Guidelines

GreatUHC: a Paper 1.21.11 Minecraft plugin that runs a UHC (Ultra Hardcore) minigame — pre-game kit selection, grace period, PvP, deathmatch — with custom kits/crafts, ported ultimate-item abilities, vanilla mechanics overrides, world-border damage, and an optional Glicko-style rating system. Java 21, Gradle, no tests, no CI.

## Project Overview

- Single plugin artifact `io.github.greatericontop:GreatUHC` (`build.gradle.kts`), version injected into `plugin.yml` via Gradle resource expansion.
- Gameplay is one linear state machine driven by a 1-tick clock plus ~20 event listeners that patch vanilla behaviour.
- Docs are user-facing only (`README.md`, `Configuring.md`, `KitsAndCrafts.md`, `GameplayChanges.md`, `RatingSystem.md`); `CompileItYourself.md` is the build guide.

## Architecture & Data Flow

**No DI container, no singletons, no static instance.** `GreatUHCMain extends JavaPlugin` owns public mutable fields; every collaborator receives `GreatUHCMain` (or a narrower manager) in its constructor and reaches shared state via `plugin.<field>`.

```
/uhc start ─► GameManager.start()
                │
                ▼
   GamePhase: WAITING → COUNTDOWN → GRACE_PERIOD → PVP → DEATHMATCH → ENDING
   (there is no pre-game phase: `/uhc start` goes straight to the grace period)
                │            │            │            │
                │      PreGameManager   GracePeriod   PVPPeriod   DeathmatchPeriod
                │      (kits, GUI)      (borders,     (shrink,    (arena gen,
                │                        spread)       PvP on)     spread, border)
                ▼
   1-tick BukkitRunnable in GameManager:
     ticksLeft-- → phase switch → clock broadcasts → game shortener
     → GameUtils.getWinner() → RatingManager.processGame(winner, ratedPlayers)
```

Key facts an editor must respect:

- `GameManager` is the only source of truth for phase and time: `getCurrentPhase()`, `getTicksLeft()`. There is no event bus for phase changes — code polls the phase or is called from the phase switch.
- Phase bodies are `static start(GameManager)` methods in `game/GracePeriod`, `game/PVPPeriod`, `game/DeathmatchPeriod`. Phase end is implicit: the next tick-switch calls the next `start()`.
- Modifiers (`uhcDoubleHeads`, `uhcSurvivalism`, `uhcRated`, …) are public booleans on `GreatUHCMain` toggled by `/greatuhc <kebab-case>`; they reset on restart. Config values live in `config.yml` and are read lazily through `plugin.getConfig()`.
- Everything runs on the main thread. There is no `runTaskAsynchronously` anywhere; the deathmatch arena generator and sugarcane pass are synchronous in-tick work. Do not introduce async Bukkit access; if you need async, marshal back with the scheduler.
- Persistence is YAML only: `config.yml` (Bukkit config API) and `ratings.yml` (raw `YamlConfiguration` held in `plugin.ratingConfig`, saved by `saveAll()` every 2400 ticks and on disable). No database, no JSON.
- **PlaceholderAPI is a hard dependency** (`plugin.yml` `depend`). The server refuses to load GreatUHC without it; `Placeholders` registers unconditionally in `onEnable()`.
- No other plugin dependency. WeaponMaster's item abilities were ported into `customitems/` (see below); do not reintroduce its dependency or `softdepend` entry.

## Key Directories

```
src/main/java/io/github/greatericontop/greatuhc/
  GreatUHCMain.java        plugin entry point, wiring, modifier flags, save/reload
  GreatUHCCommand.java     /greatuhc (aka /uhc) admin panel + toggles, TabCompleter
  RecipesCommand.java      /uhcrecipes — unlock custom recipes
  Placeholders.java        PlaceholderAPI expansion (%greatuhc_*%)
  FightingDisplay.java     "currently fighting" HUD/state
  game/                    GameManager phase machine, StartCommand, per-phase starters
  game/pregame/            PreGameManager (Kit enum, kit loadouts), kit-selector GUI
  customitems/             Crafts recipe registry, CraftLimiter, CraftNotifications,
                           item-specific listeners (bloodlust, sugar cookie, vitality, …),
                           ported ultimate abilities (Anduril, Ares, Artemis, Assassin's Blade,
                           Death's Scythe, Dragon Armor/Sword, Excalibur, Exodus, Expert Seal,
                           Scorpion Bow, Warlock Pants) + ItemIdUtil
  mechanics/               Vanilla overrides: damage math, drops, hunger, anvil, TNT,
                           mob spawning, border damage, grace-period protection
  rating/                  RatingCalc (pure math), RatingManager, history persistence,
                           /uhcrating, TrueDamageHandicapListener
  scoreboard/              SidebarService: Hypixel-style sidebar, per-player scoreboards
  util/                    GameUtils, GreatCommands arg parsing, TrueDamageHelper,
                           XYZ record, vendored OpenSimplex2
  worldgentweaks/          CustomSugarcane chunk-populate override
src/main/resources/        plugin.yml, config.yml
setup_files/               globalscoreboard.yml (alternative AnimatedScoreboard config)
assets/                    doc screenshots only — never shipped
```

## Development Commands

Uses the Gradle wrapper (Gradle 9.9.3). JDK 21 toolchain; no local installs beyond a JDK.

```bash
./gradlew build        # → build/libs/GreatUHC-<version>.jar
./gradlew compileJava  # fastest compile-only check
./gradlew runServer    # Paper 1.21.11 + PlaceholderAPI dev server (run/)
```

`runServer` comes from the `xyz.jpenilla.run-paper` plugin. It downloads Paper 1.21.11 and PlaceholderAPI 2.11.6 into `run/`, installs the built plugin jar, and auto-accepts the EULA. Run directory contents (`run/`) are gitignored.

PlaceholderAPI is resolved from `https://repo.extendedclip.com/releases/` (pinned 2.11.6, `compileOnly`). The old `content/repositories/placeholderapi` path is dead; do not restore it.

Deploy: drop the jar into a Paper 1.21.11 server's `plugins/` folder and restart. No CI, no lint, no test sources.

## Code Conventions & Common Patterns

- **License header:** every `.java` file starts with the identical GPLv3 block (`Copyright (C) 2023-present greateric.`). Copy it into new files.
- **Naming:** `XxxListener` (event handlers), `XxxManager` (stateful services), `XxxCommand` (executors), `XxxPeriod` (phase starters), `XxxUtils`/static helpers. `uhc`-prefixed camelCase for modifier flags; kebab-case for `/uhc` subcommands. SCREAMING_SNAKE is used for both true constants and mutable cached config.
- **Listener shape:** `implements Listener`, registered in `GreatUHCMain.onEnable()`; handlers are `@EventHandler()` (empty parens), often with a first-line guard `if (...) return;`. Cancel the event rather than reimplementing vanilla logic.
- **Command shape:** `implements CommandExecutor, TabCompleter`; parse with `GreatCommands.argumentString/argumentInteger/...` (return `@Nullable`), then a flat `switch`/`if` chain on the subcommand. Permissions are enforced by `plugin.yml` only — do not add `hasPermission` checks.
- **Damage changes** belong in `mechanics/UHCCustomDamage` (single damage-multiplier pipeline) or `util/TrueDamageHelper.dealTrueDamage` (armor-bypassing true damage). Rating handicap multipliers are applied via `RatingManager`.
- **Custom items:** recipes use `NamespacedKey("uhc", "<key>")`; `"uhc"` namespace is the "is custom" test. Behaviour flags go in the item's `PersistentDataContainer`. Lore-line string matching is also used for some items — prefer PDC for new code, and do not break existing lore matches.
- **Adding a craft requires three edits:** recipe in `customitems/Crafts`, limit in `customitems/CraftLimiter` (the `CraftItemEvent` switch is the de facto catalogue), and, if it should notify, `CraftNotifications`. If the craft needs an ability, add a listener that matches its `id:` lore line through `ItemIdUtil.hasId(item, "id: NAME")`.
- **Ultimate item identity** is the first lore line `id: NAME` (see `Crafts`). Each ported ability is a `Listener` (or a registered `BukkitRunnable` for held/worn effects) wired in `GreatUHCMain.onEnable()`.
- **True damage:** `TrueDamageHelper.dealTrueDamage(target, amount)` bypasses armor and does not fire `TrueDamageEvent`. Item abilities call the 3-arg overload with a cause (`"uhc:excalibur"`, `"uhc:ares"`, `"uhc:scythe"`), which fires `TrueDamageEvent` so `TrueDamageHandicapListener` can apply rating handicaps. `"uhc:scythe"` is intentionally exempt.
- **Config pattern:** no DTOs. Read keys directly (`plugin.getConfig().getInt("pvp_time")`, dotted paths); managers that cache values expose `reloadFromConfig()` and are called from `GreatUHCMain.doReload()`. New keys need defaults in `config.yml` with a comment, plus a code-level default for safety.
- **Messages:** no i18n files. Hardcoded `§` colour codes; `&` codes only for the configurable `game_shortener.message` (translated with `ChatColor.translateAlternateColorCodes`). Adventure `Component` for click/hover UI and titles, `Bukkit.broadcastMessage(String)` for plain broadcasts.
- **State maps:** player-scoped state is `HashMap<UUID, …>`/`HashSet<UUID>` fields on the owning listener or manager. Clean up on quit/death in the relevant listener.
- **Java level:** 21 (`build.gradle.kts` toolchain, Paper 1.21 requirement). Records, text blocks, switch arrows, and pattern matching are all available; Paper API is required (Adventure).
- Avoid: async Bukkit calls, new global singletons, config objects, message bundles, tests-less structural refactors of `Crafts`/`CraftLimiter` (single 1000-line registry by design).

## Important Files

| File | Why it matters |
|---|---|
| `build.gradle.kts` | Build, versions, `compileOnly` deps, resource expansion, `runServer` |
| `settings.gradle.kts`, `gradlew`, `gradle/wrapper/` | Gradle project + wrapper (Gradle 9.9.3) |
| `src/main/resources/plugin.yml` | Main class, commands, permissions, `softdepend`; `version` is `'${project.version}'` — never hardcode |
| `src/main/resources/config.yml` | All tunables (phase ticks, borders, deathmatch terrain, spread, border damage, rating hyperparameters) |
| `GreatUHCMain.java` | Wiring, modifier flags, `saveAll()`, `doReload()` |
| `game/GameManager.java` | Phase state machine, clock broadcasts, game shortener, winner → rating settlement |
| `game/pregame/PreGameManager.java` | `Kit` enum and every kit loadout |
| `customitems/Crafts.java` | All custom recipes and item factories |
| `customitems/CraftLimiter.java` | Per-player craft counts and special-case side effects |
| `mechanics/UHCCustomDamage.java` | Central damage multiplier pipeline |
| `customitems/ItemIdUtil.java` | `id:` lore-line matching for all custom items |
| `customitems/*ItemListener.java` | Ported WeaponMaster ultimate abilities |
| `util/TrueDamageHelper.java` | True damage application, with/without `TrueDamageEvent` |
| `rating/TrueDamageHandicapListener.java` | Rating handicap on item true damage |
| `rating/RatingCalc.java` | Pure, Bukkit-free rating math — the only easy unit-test target |
| `rating/RatingManager.java` | Rating API over `ratings.yml`; `processGame()` settlement |
| `util/GameUtils.java` | `freezePlayers`, `getWinner`, shuffles |
| `Placeholders.java` | Outward-facing read API consumed by the optional scoreboard |

## Runtime/Tooling Preferences

- Build: **Gradle wrapper only**, Kotlin DSL. Output jar contains only plugin classes and resources — all dependencies are `compileOnly`, nothing is shaded or relocated.
- Runtime: **Paper 1.21.11** (`api-version: 1.21`), **JDK 21**. Required: PlaceholderAPI (hard dependency). Required worlds: `world` and `world_nether` (rename via `config.yml` if different). Built-in Hypixel-style sidebar by default (`scoreboard.enabled`); AnimatedScoreboard only as an alternative with the sidebar off.
- Clean clone builds without local artifacts: every dependency resolves from Maven repositories. WeaponMaster is no longer used.
- No formatting/lint enforcement configured (no `.editorconfig`, checkstyle, spotless). Match surrounding style; the codebase is 4-space indented with two-space `return` guard clauses and blank-line padding.
- Keep `KitsAndCrafts.md`, `GameplayChanges.md`, and `Configuring.md` in sync when you add player-visible kits, mechanics, commands, or config keys.

## Testing & QA

- **There are no automated tests and no test framework.** `src/test/` does not exist; `build.gradle.kts` declares no test dependencies. `./gradlew test` is a no-op.
- Verification is manual, in-game, on a running Paper 1.21.11 server (`./gradlew runServer`). Minimum smoke path:
  1. `./gradlew runServer`, confirm `GreatUHC finished setting up!` and `Successfully registered internal expansion: GreatUHC` in the console.
  2. `/uhc start` → observe GRACE_PERIOD → PVP → DEATHMATCH transitions.
  3. `/uhc` toggles the modifier you touched; `/uhc debug clock <seconds>` jumps phases; `/uhc debug toggle` enables `plugin.debugMsg(player, …)` tracing.
  4. `/uhcrating` and `/uhcrecipes` for the secondary commands; `/uhc debug sidebar [lobby|match|spectator|ending]` dumps the sidebar layout to the sender.
- For changes to rating math (`RatingCalc`), compute expected values by hand or in a scratch script before trusting in-game results — the algorithm is documented in `RatingSystem.md`.
- If you add tests, use JUnit 5 and mirror the package layout under `src/test/java`; target pure classes (`RatingCalc`, `util/XYZ`, `util/OpenSimplex2`) first. Everything else imports `org.bukkit` and needs MockBukkit or a live server.
- Known pre-existing defects (do not "fix" incidentally unless in scope): `/uhc` panel's drop-stone toggle calls the dead subcommand string `drop-stone` instead of `all-drop-stone`; `border_damage.ignore_buffer_when_border_stops` is read but never used; `GameHistoryEntry.deserialize` reads a nonexistent `opponentName` key.

## Committing Changes

- Commit after each coherent, verified change. Do not leave a finished fix or feature uncommitted.
- One concern per commit. Keep unrelated edits out; do not mix a bug fix with a refactor or a docs sweep.
- Use Conventional Commits in English: `feat:`, `fix:`, `style:`, `docs:`, `refactor:`, `test:`, `chore:`. Subject is imperative, lower-case after the prefix, no trailing period.
- Stage only the files for the task. Include new source files and both `lang/en_US.yml` and `lang/zh_CN.yml` when messages change. Exclude `build/`, `run/`, logs, `*.bak`, local plan notes, and throwaway scripts.
- Verify before committing: `./gradlew compileJava` for code changes; `./gradlew build` when resources, `plugin.yml`, or `config.yml` change. A docs-only change needs no build.
- Use the configured signing key. Never commit with `--no-gpg-sign` or bypass signing.
- Do not push, amend published commits, or force-push unless the user asks.
