# GreatUHC

![Showcase](https://github.com/greatericontop/GreatUHC/blob/main/assets/deathmatchShowcase.png?raw=true)

## Features

- Built for a server: automatic queue, lobby, one match at a time, 2-100 players
- **Game phases**: grace period, PvP period, deathmatch, ending; kit selection in the lobby
- Every match runs in its own world pair, deleted when the match ends
- Configurable game modifiers: a fixed set, or independent random draws per match
- Custom kits and crafts, each one switchable in the config ([details](https://github.com/greatericontop/GreatUHC/blob/main/KitsAndCrafts.md))
- Player statistics in SQLite, MySQL or PostgreSQL, with `/uhctop` and an optional rating system
- Simplified Chinese and English messages
- Built-in Hypixel-style sidebar, no scoreboard plugin required
- Loot chests, reconnect bodies, and spectators ([gameplay list](https://github.com/greatericontop/GreatUHC/blob/main/GameplayChanges.md))
- Lobby teams with a menu, team chat, shared spawns, no friendly fire and a team win

## Commands

`/uhc start` (alias `/uhcstart`) - starts a match immediately, ignoring the queue

`/uhctop [kills|wins|rating|games|deaths|damage_dealt|mobs_killed|ores_mined]` - shows the leaderboard (default: wins)

`/uhcrating [player]` - shows a rating and the recent matches

`/uhcteam <invite|accept|deny|leave|kick|list|menu> [player]` - manages your lobby team (`/tc <message>` for team chat)

`/uhcrecipes` - unlocks every enabled custom recipe

`/uhc` - prints the grouped admin help; `/uhc help` prints the same text
- `/uhc start` - starts a match immediately, ignoring the queue
- `/uhc stop` - ends the running match without a winner
- `/uhc queue time <seconds>` - sets the queue timer
- `/uhc config` - opens a chest GUI: kit selection, craft reset, config reload, debug usage
- `/uhc modify` - lists the runtime switches; `/uhc modify <id> [on|off]` toggles one
- `/uhc modify list` - shows this match's modifiers; `/uhc modify <id>` shows whether one is active
- `/uhc debug` - prints the debug usage: `toggle`, `phase <phase>`, `crafts`, `clock <seconds>`,
  `rating <player> <rating> <rd>`

## Installation

Download the jar file, place it in the plugins folder together with [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/), and restart the server.
GreatUHC will not load if PlaceholderAPI is missing.

## Setup & Configuring

[Click here to go to the setup and config guide.](https://github.com/greatericontop/GreatUHC/blob/main/Configuring.md)

## Support

To get support, report bugs, or make feature requests, please go to the [issues page](https://github.com/greatericontop/GreatUHC/issues).
