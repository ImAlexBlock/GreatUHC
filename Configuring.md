# Configuring Guide

## Config file (`config.yml`)

Most of the settings of the plugin can be changed in this file.
The explanations for each setting are in the file itself.
`/uhc config` → Reload Config reloads the config, the language file, and the kit list.

## Language

`language` selects the server-wide language (`zh_CN` or `en_US`).
The plugin copies `lang/<language>.yml` into `plugins/GreatUHC/lang/` on first start.
Edit that copy to change wording; keys missing from it fall back to the bundled English file.
The client locale is never used.

## Database

Statistics and ratings are stored in a database.

```yaml
database:
  type: sqlite          # sqlite | mysql | postgresql
  sqlite_file: "greatuhc.db"
  host: 127.0.0.1
  port: 3306
  name: greatuhc
  user: root
  password: ""
  pool_size: 4
```

- SQLite needs no extra service; the file appears in `plugins/GreatUHC/`.
- MySQL and PostgreSQL use the given credentials; `pool_size` applies to them only.
- HikariCP and the three JDBC drivers are downloaded by Paper from `plugin.yml` (`libraries:`), nothing is shaded.
- Tables: `uhc_player`, `uhc_stats`, `uhc_match`, `uhc_match_player`, `schema_version`.
- Queries run on a dedicated thread; match results are written in one transaction when a match ends.

## Queue

```yaml
queue:
  min_players: 2
  max_players: 100
  base_wait_seconds: 600
  reduce_per_join_seconds: 60
  min_wait_after_reduce_seconds: 60
  start_at_max_players_seconds: 10
```

- The queue starts when `min_players` players are in the lobby.
- Every additional player removes `reduce_per_join_seconds` from the timer, never below
  `min_wait_after_reduce_seconds`.
- A full match starts after `start_at_max_players_seconds`.
- The timer never increases because of a join. If players drop below `min_players`, the countdown is cancelled.
- `/uhc start` skips the queue; `/uhc queue time <seconds>` sets the timer.

## Lobby and the return item

```yaml
lobby:
  world: world
  spawn: [0.5, 100.0, 0.5]
  return_item:
    enabled: true
    material: COMPASS
    slot: 8
    target_server: lobby
```

- The lobby world is used while no match is running, and everyone returns to it when a match ends.
  Point `lobby.world` at an existing world; when it is missing the plugin falls back to the first loaded world.
- On startup the plugin builds the spawn platform at `lobby.spawn`: a 9×9 bedrock floor one block below the
  spawn point and a fence ring around it, with the world spawn moved onto it. It also sets the lobby to peaceful,
  turns mob spawning, daylight and weather cycles off, and cancels fall damage there. A flat lobby world works.
- The return item sends a `Connect` plugin message on the `BungeeCord` channel. Velocity needs
  `bungee-plugin-message-channel = true` in `velocity.toml`.

## Teams

```yaml
team:
  mode: solo          # solo | team
  min_players: 4      # online players needed before anyone may team up
  max_size: 3         # hard cap for one team
  invite_expire_seconds: 60
```

`team.mode: team` turns on lobby teams; `solo` keeps the classic free-for-all. Team mode also needs
`scoreboard.enabled: true`, because the sidebar carries the per-viewer name-tag colours; the plugin logs a warning
and keeps teams off when the sidebar is disabled.

- The cap is `max_size`, further limited to half the lobby rounded up: with `min_players: 4` and `max_size: 3`
  the cap is 1,1,1,2,3,3,3 for 1 to 7 online players. A team over the cap when someone leaves is disbanded.
- Lobby players get a head in hotbar slot 7. It opens a menu with one head per lobby player: left click invites,
  left click on an invite accepts it, right click denies it, and the leader right-clicks a teammate to kick.
- Commands: `/uhcteam <invite|accept|deny|leave|kick|list|menu> [player]` and `/tc <message>` for team chat.
- Teams are frozen at the match start. Teammates cannot damage each other by melee or projectile, and each team
  spawns on one spot: the leader on the safe anchor, the rest within two blocks of it.
- Teammates see each other's name tags in green and everyone else in red. The sidebar adds a "Your team" section
  that marks a dead teammate.
- The deathmatch arena puts one team per ring position. A whole team wins together: every living member is a
  winner in the statistics and in the rating settlement.

## Per-match worlds

Every match creates `uhc_match_<id>` and `uhc_match_<id>_nether` with random seeds.
Both are unloaded and deleted when the match ends; leftover folders from a crash are removed at startup.
`overworld_main_border_start` and `nether_main_border_start` are applied to the fresh worlds.

## Disconnect and death

```yaml
disconnect:
  reconnect_seconds: 120
loot_chest:
  expire_seconds: 180
```

A participant who disconnects leaves a zombie with their armor, weapon and health.
Reconnecting inside `reconnect_seconds` restores the player at the body's position.
If the zombie dies or the window expires, the player is eliminated.

Deaths (and expired bodies) create a loot chest instead of scattered items. The chest holds up to a double chest of
items and is destroyed, contents included, after `expire_seconds`.
Chests cannot be broken or emptied by hoppers while they last.

## Game Modifiers

```yaml
modifies:
  mode: random
  default_enabled: [hot_hands, better_tools, loot_chest, natural_talent, dynamic_balance, focus_fight]
  pool:
    humid: { enabled: true, chance: 0.15 }
```

- `mode: default` applies only `default_enabled`.
- `mode: random` applies `default_enabled` plus every pool entry whose own `chance` roll succeeds.
  Every entry is drawn independently, so a match can get all, some, or none of them.
  The roll is silent at match start; the reveal after the freeze and the chat summary show only the drawn random entries.
- Available ids: `hot_hands`, `better_tools`, `loot_chest`, `natural_talent`, `dynamic_balance`, `focus_fight`,
  `humid`, `shallows`, `lumberjack`, `triple_ore`, `golden_leaves`, `no_fall_damage`, `no_shield`, `ancient_combat`,
  `silence_fix`, `crazy_enchant`, `no_bow`, `unbreakable`.
- `/uhc modify list` shows this match's modifiers; `/uhc modify <id>` shows whether one is active.
- The book in the lobby previews the configured default and random catalogue; the command shows only the current match.

`dynamic_balance` is what makes a match rated; `focus_fight` is the old survivalism damage reduction.

## Kits

```yaml
kits:
  enabled: [ARMORER, STONE_GEAR, ENCHANTER, FIRE_LORD]
```

Only the listed kits appear in the selector, packed from the first slot.
The selector sits in hotbar slot 0 in the lobby and during the pre-game fight, so a kit can be chosen before
the match starts; the choice is kept until the match ends.
A player who never picks a kit gets a random enabled kit.
Available: `ARMORER`, `STONE_GEAR`, `ECOLOGIST`, `ENCHANTER`, `ARCHER`, `FIRE_LORD`, `MONSTER_TRAINER`, `FATE`.

## Crafts

```yaml
crafts:
  enabled:
    light_apple: true
    ...
```

Keys are the `uhc` recipe keys. A disabled craft is not registered, so it never appears in the recipe book, and the
craft event is cancelled as well. Unknown keys are logged at startup.
Each player may craft each ultimate item once per match; a second attempt is cancelled.

## In-game options (`/uhc`)

![](assets/uhcPanel.png)

Admin options:

- `/uhc modify` - prints one clickable line per runtime switch
- `/uhc modify <id> [on|off]` - flips a switch, or sets it when `on`/`off` is given

|id|effect|
|---|---|
|`double-heads`|players drop two heads|
|`powerful-heads`|player heads also give resistance|
|`mining-modifier`|ores drop extra|
|`starting-heads`|everyone gets 3 heads at the start|
|`random-ultimate`|everyone gets the same random ultimate at the start|
|`old-pvp`|1.8-style combat: no attack cooldown, shields cannot be crafted, axes deal no damage (default on)|
|`enhanced-kits`|enhanced kit loadouts|

Every switch is runtime only: it resets to its default when the server restarts.

Debug options:

- `/uhc debug toggle` - toggles debug output
- `/uhc debug phase <phase>` - jumps straight to `waiting`, `countdown`, `starting`, `grace_period`, `pvp`,
  `deathmatch` or `ending`. A match phase needs match worlds, so `/uhc start` first; from the lobby the
  command refuses.
- `/uhc debug crafts` - opens a chest GUI of every craft result; click an item to take one
- `/uhc debug clock <seconds, positive or negative>` - changes the current phase clock
- `/uhc debug rating <player> <rating> <rd>` - sets a rating directly

Other commands:

- `/uhc stop` - ends the match without a winner
- `/uhc queue time <seconds>` - sets the timer while the queue is counting down
- `/uhc config` - chest GUI: kit selection, craft counter reset, config reload, debug usage

## Leaderboard

`/uhctop [kills|wins|rating|games|deaths|damage_dealt|mobs_killed|ores_mined]` prints the top 10.
The default is `wins`.

## Scoreboard

The built-in Hypixel-style sidebar is on by default; no extra plugin is needed.
It uses a centered title, left-aligned rows and blank lines between sections.
Set `scoreboard.footer` in `config.yml` to choose the bottom text or server address.
The default footer is `何意味`, in bold gold. Sidebar text lives in `lang/<language>.yml`.
Preview a layout with `/uhc debug sidebar [lobby|match|spectator|ending]`.

The sidebar gives every player a private scoreboard, so it conflicts with external
scoreboard plugins. Keep one of them: set `scoreboard.enabled: false` to run a plugin instead.

### AnimatedScoreboard (alternative)

1. Set `scoreboard.enabled: false`.
2. Download and install [AnimatedScoreboard](https://www.spigotmc.org/resources/animatedscoreboard.20848/).
3. Run the server once to generate the config files.
4. Replace the `globalscoreboard.yml` file in `plugins/AnimatedScoreboard/scoreboards` with [this prewritten one](https://github.com/greatericontop/GreatUHC/blob/main/setup_files/globalscoreboard.yml).

### Customizing and/or using a different scoreboard plugin

GreatUHC requires [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/).
GreatUHC will not start if PlaceholderAPI is missing.
You can use the following placeholders in your own scoreboards:

- `%greatuhc_border_0%` - shows the world border size in the player's current world
- `%greatuhc_border_my_world%` - shows the world border size in the world "my_world" (you can change the name)
- `%greatuhc_playersalive%` - shows how many participants are alive
- `%greatuhc_currentlyfighting%` - shows the health of the player you're currently fighting (if you've hit them in the last several seconds)
- `%greatuhc_timeleft1%` - shows the name of the next phase (will look like "PvP Enables in" or "Deathmatch in")
- `%greatuhc_timeleft2%` - shows the actual time until the next phase (will look like "6 minutes" or "28 seconds")
- `%greatuhc_myrating%` - shows your rating, colored
- `%greatuhc_myratingcolor%` - the color of your rating
- `%greatuhc_colorednamedisplay%` - your name in the rating's color

## Custom world generation (optional)

GreatUHC generates its own world generation datapack at startup, so nothing has to be installed. Before the worlds load, the plugin writes `<world>/datapacks/greatuhc-worldgen/` from the server's vanilla worldgen data plus the values in `worldgen.yml`.

By default it removes oceans and beaches, smooths extreme mountains, lowers the world bottom to -32 (352 blocks tall), raises the cave floor, and adjusts ore frequencies. Every value is exposed in `worldgen.yml`: vertical range, continentalness/ridge shaping, cave heights, carver probabilities, vein size/discard chance, and per-ore attempt counts and height ranges.

- Changes take effect on the next server restart; `/uhc reload` never changes the loaded worlds (turning it off removes the datapack on the next restart).
- The vertical range never shrinks around chunks that already exist. When the world already has chunks outside the configured range, the generated `min_y`/`height` expand to cover them and the console shows a warning; the stored light of those chunks stays valid.
- To apply a smaller configured range, delete the world folder and restart. Terrain and ore changes only affect chunks generated later; existing chunks are kept.
- Match worlds created at runtime reuse the registries loaded at startup, so they get the same generation.

In `config.yml`, you'll also find some world generation tweaks (just one for now):

- Modified sugar cane generation changes sugar cane to generate more randomly near all bodies of water, so it's less RNG dependent to find sugar cane.

## Rating system

[See `RatingSystem.md` for more information.](https://github.com/greatericontop/GreatUHC/blob/main/RatingSystem.md)

## Permissions

- `greatuhc.admin` - access to `/uhc` and `/uhc start` (alias `/uhcstart`) (op)
- `greatuhc.uhcrecipes` - access to `/uhcrecipes` (everyone)
- `greatuhc.uhcrating` - access to `/uhcrating` (everyone)
- `greatuhc.uhctop` - access to `/uhctop` (everyone)
- `greatuhc.bypass` - join a running match as a spectator (op)
- `greatuhc.team` - access to `/uhcteam` and `/tc` (everyone)
