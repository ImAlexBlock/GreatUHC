# GreatUHC

![Showcase](https://github.com/greatericontop/GreatUHC/blob/main/assets/deathmatchShowcase.png?raw=true)

## Features

- Built for a server: automatic queue, lobby, one match at a time, 2-100 players
- **Game phases**: starting (kit selection), grace period, PvP period, deathmatch, ending
- Every match runs in its own world pair, deleted when the match ends
- Configurable game modifies: a fixed set, or independent random draws per match
- Custom kits and crafts, each one switchable in the config ([details](https://github.com/greatericontop/GreatUHC/blob/main/KitsAndCrafts.md))
- Player statistics in SQLite, MySQL or PostgreSQL, with `/uhctop` and an optional rating system
- Simplified Chinese and English messages
- Loot chests, reconnect bodies, and spectators ([gameplay list](https://github.com/greatericontop/GreatUHC/blob/main/GameplayChanges.md))

## Commands

`/uhcstart` - starts a match immediately, ignoring the queue

`/uhctop [kills|wins|rating|games|deaths|damage_dealt|mobs_killed|ores_mined]` - shows the leaderboard (default: wins)

`/uhcrating [player]` - shows a rating and the recent matches

`/uhcrecipes` - unlocks every enabled custom recipe

`/uhc` - admin panel
- `/uhc stop` - ends the running match without a winner
- `/uhc queue-time <seconds>` - sets the queue timer
- `/uhc extend-clock <seconds>` - extends the game clock by the specified amount
- `/uhc crafts` - clears the craft counters
- `/uhc reload` - reloads the config and the language file
- `/uhc modifies <id>` - shows whether a modify is active
- `/uhc debug-mode` - toggles debug mode

## Installation

Download the jar file, place it in the plugins folder together with [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/), and restart the server.
GreatUHC will not load if PlaceholderAPI is missing.

## Setup & Configuring

[Click here to go to the setup and config guide.](https://github.com/greatericontop/GreatUHC/blob/main/Configuring.md)

## Support

To get support, report bugs, or make feature requests, please go to the [issues page](https://github.com/greatericontop/GreatUHC/issues).
