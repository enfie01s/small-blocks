# SmallBlocks

A Minecraft server plugin that cuts full blocks into thin pieces. Different pieces can share one block space,
like the Microblocks mod. Players don't need a mod or a resource pack.

## Installing

It needs [Paper](https://papermc.io) 26.1.2 and Java 25, and no other plugins. Put the jar in the server's
`plugins` folder and restart. To update, replace the old jar: pieces and settings are kept.

To get the jar, build it (see [Changing the plugin](#changing-the-plugin)) or download it from the latest
**CI** run under **Actions**.

## Using it

1. Put a full block (planks, stone, logs, wool, glass and so on) in a **stonecutter** and choose a piece:

   | Piece | Size | From one block |
   | --- | --- | --- |
   | Slab | 1/2 thick | 2 |
   | Panel | 1/4 thick | 4 |
   | Cover | 1/8 thick | 8 |
   | Quarter Block | 1/2 by 1/2, full length | 4 |
   | Strip | 1/4 by 1/4, full length | 16 |
   | Post | 1/4 by 1/4, through the middle | 16 |
   | Corner | 1/2 each way | 8 |

2. Hold the piece. A glowing outline shows where it will go: click the **middle** of a face to lay it flat,
   or near an **edge or corner** to put it there.
3. **Right-click** to place it. A piece is shortened to fit beside the ones already in that space,
   in the gap you click.
4. **Left-click** a piece to take it back.

In creative mode, `/smallblocks` opens a menu: click a block, then a piece, to get 64 of it. Add part of a name
to see only those blocks, such as `/smallblocks oak`. It doesn't open in survival, where pieces have to be cut.
Pieces can't be listed in the creative inventory itself.

For a table, put the panel at the top of the space first, then the strips under it as legs.

Pieces can't be turned back into blocks, and normal blocks can't share a space with them. Explosions and
pistons don't move or break them.

Placing and breaking follow the same rules as normal blocks: claims (such as
GriefPrevention), EssentialsAntiBuild and spawn protection all apply. Players also need the `smallblocks.use` permission, which everyone has unless
you deny it in a permissions plugin, and `smallblocks.menu` for the creative menu.

## Known limits

- A piece shows the whole block's texture squeezed to its size. Plugins can't crop it without a resource pack.
- Players on Bedrock probably can't see pieces, but can still bump into them.
- Java players need version 1.20.5 or newer for solid pieces to be the right size.
- A cover with no block behind it is solid to 1/4 of a block, not 1/8, to keep the server fast.
- Pieces are solid only near players. Animals and dropped items further away fall through them.

## WorldEdit and clearing entities

Small blocks are entities, so WorldEdit only includes them when told to: `//cut -e` removes them, and
`//copy -e` with `//paste -e` copies them. `//set air` and a plain `//cut` leave them floating. `-e` includes
every other entity in the selection too, such as item frames.

- `//undo` brings removed pieces back.
- `//rotate` works in quarter turns to the left or right. `//flip` and tipping pieces over don't.
- Pasting onto a piece that's already there keeps the old one.

**`/killall all` and `/kill @e` delete every piece in the loaded world for good.** Use `/killall mobs` or
`/killall monsters` instead.

## Settings

`plugins/SmallBlocks/config.yml`, made on first start. Each setting is explained there.
If the server or players' games slow down around big builds, lower `max-pieces-per-chunk` or `view-distance`.

## How it works

Each piece is a block display saved in the world, so backups include it. What makes it solid isn't saved:
invisible shulkers shrunk to cubes, made only within `solid-distance` of a player and at most 300 for each
player. Only cubes can be solid, so a panel in mid-air takes 16, but one lying against a full block takes 1,
with the rest of the cube hidden in that block.

Game rules see those shulkers as monsters. SmallBlocks lets its own through claim flags such as
`NoMonsterSpawns`. If another plugin still removes them, pieces there aren't solid and the log says so once.

If you remove the plugin, pieces stay visible but can't be broken or stood on. To remove them all as well,
run `/minecraft:kill @e[type=minecraft:block_display]` in each area first. That also removes any other
plugin's block displays.

## Changing the plugin

1. Change the source, and raise `<version>` in `pom.xml`.
2. Run `bash build.sh`. It runs the tests and builds `target/SmallBlocks-<version>.jar` in Docker, so Java isn't
   needed. With Java 25 and Maven installed, `mvn package` does the same.
3. Commit it and open a pull request. CI runs the tests and keeps the jar.

When Paper moves to a new Minecraft version, change `<paper.version>` in `pom.xml` and build again.
