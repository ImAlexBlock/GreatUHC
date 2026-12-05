# Mechanics in Detail

These are all the changes that GreatUHC implements explained in detail!

### Quality of life

- Fixed absorption effect not working if you already have a stronger effect that ran out

### Match flow

- The lobby queue starts a match automatically; `/uhc start` (alias `/uhcstart`) starts one at any time
- Every match runs in its own overworld and nether, deleted afterwards
- Players who disconnect leave a zombie body with their gear; reconnecting restores them
- With the `loot_chest` modify active, deaths and expired bodies create a loot chest instead of scattered items;
  the chest takes the death block when it is air or fluid, otherwise the nearest air or fluid within the
  surrounding 3x3x3, and as a last resort it replaces a breakable block; the hologram shows the victim, death
  cause, killer, and remaining time; expiry plays an explosion particle and sound and destroys the loot
- The vanilla locator bar (the player-tracking bar above the hotbar) is disabled in plugin worlds
- Waiting and countdown players cannot attack each other in the lobby
- The next match world and the deathmatch arena are prepared ahead of time (lobby wait and the last
  minute of PVP), so phase changes do not generate chunks in a single tick
- Eliminated players and bypass holders watch as spectators and keep a "return to lobby" item

### Teams

With `team.mode: team` players form teams in the lobby, up to the configured cap. A team shares one spawn spot at
the match start and in the deathmatch arena, cannot damage its own members, and wins together. Teammates read each
other's name tags in green; the sidebar lists them and marks a dead teammate. `/tc` is a team-only chat.

### Game Modifiers

With `modifies.mode: random`, every enabled pool entry is rolled independently, so any combination can appear.
The roll happens silently at match start; after the 10-second freeze the drawn random modifiers are revealed one at a time,
and the chat summary lists only those random draws between two dividers. Default modifiers apply silently and are not revealed.
The full catalogue:

- Hot Hands: metal ore and raw-meat drops come out smelted
- Better Tools: crafted tools get Efficiency III and Unbreaking I
- Loot Chest: deaths create a timed loot chest
- Natural Talent: listed stone variants drop cobblestone (not with silk touch)
- Dynamic Balance: rating based damage multipliers, and rated games
- Focus Fight: less damage from non-PvP sources
- Humid: players never catch fire, but lava and fire blocks still hurt
- Shallows: fishing rods cannot be crafted
- Lumberjack: breaking one log breaks the whole tree
- Triple Ore: ores drop three times as much
- Golden Leaves: any leaf can drop a golden apple
- No Fall Damage: fall damage is cancelled
- No Shield: shields cannot be crafted
- Ancient Combat: participants' attack speed is fixed
- Silence Fix: nametags hidden, time frozen at midnight
- Crazy Enchant: participants start with a huge level and the enchanting table always holds lapis
- No Bow: bows cannot be crafted
- Unbreakable: crafted items are unbreakable

### PvP

- Players drop heads on death, which can be eaten
  - They can also be made into golden heads for more healing
- Players drop gold on death and give their killers the strength effect for a few seconds
- PvP rules follow the `old-pvp` switch, which is on by default
  - On: no attack cooldown, shields cannot be crafted, axes deal no damage
  - Off: modern PvP rules (attack cooldown, craftable shields, normal axe damage)
- Enchantments are buffed
  - Sharpness now gives +1.25 damage per level (similar to in 1.8)
  - Protection gives slightly more damage reduction

### Gameplay changes

- Baby animals grow faster
- Diamonds have a small chance to spread to other blocks
- Hunger is modified
  - Generally it decreases slower, but exhaustion is faster if you're low on health or are close to the border
- Item drops are tweaked
  - Iron and gold drop ingots and have a small chance to double
  - (Configurable) Andesite, diorite, and granite drop cobblestone
  - Flint has a higher drop rate
  - Mobs drop more loot and experience
    - Skeletons have a 15% chance to drop a new bow
    - Endermen always drop a pearl
    - Creepers drop extra gunpowder
  - All leaves drop apples (including when mined with shears), with oak and dark oak leaves having a higher chance
  - Nether gold ore drops significantly less gold
- Blazes can spawn in the open nether outside a fortress
- Endermen won't teleport when they are hit
- The world border deals constant true damage, rather than scaling with distance
- You take less damage from natural sources
