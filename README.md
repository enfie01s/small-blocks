# SmallBlocks

**Build with pieces smaller than a block, on a normal Minecraft server.** SmallBlocks cuts full blocks into slabs,
panels, covers, strips, posts and corners, and lets them share one block space. Make real tables, chairs,
bookcases and window frames, with no mod for players to install.

![A room with a table, two chairs, a filled bookcase, shelves, a window frame and a chequered rug, all made of small pieces](docs/images/room.jpg)

*Drawn from the plugin's real piece sizes. In the game, pieces use Minecraft's own textures.*

## What makes it good

- **Nothing for players to install.** It's a server plugin, so anyone on Java Edition 1.20.5 or newer can join and build.
- **Bedrock players see it too.** Phones, tablets and consoles that join through [Geyser](https://geysermc.org) see each
  piece in its real shape and texture, in the world and in the inventory.
- **Each piece has its own picture** in the inventory and the stonecutter, from a small resource pack the server offers.
- **Pieces share a block space.** A table top and four legs fit in one block.
- **You can stand on them.** Pieces are solid in their own shape, down to a strip an eighth of a block wide.
- **You see it before you place it.** A glowing outline shows where the piece will go, and it's cut to fit
  beside what's already there.
- **Over 300 blocks to cut**, in seven shapes, at an ordinary stonecutter. Nothing is wasted: the pieces from one block
  always add up to that block.
- **Your protection still works.** Claims, spawn protection and build permissions apply as they do to normal blocks.
- **Big builds stay fast.** Pieces only become solid near players, with a limit for each player. In a test with 10,000 pieces on a
  Mac, the server took about 9 ms a tick with five players nearby. It has 50 ms to spend.
- **Builds are saved in the world**, so your normal backups include them.

## The pieces

![The seven pieces: slab, panel, cover, quarter block, strip, post and corner](docs/images/pieces.png)

| Piece | Size | From one block |
| --- | --- | --- |
| Slab | 1/2 thick | 2 |
| Panel | 1/4 thick | 4 |
| Cover | 1/8 thick | 8 |
| Quarter Block | 1/2 by 1/2, full length | 4 |
| Strip | 1/8 by 1/8, full length | 64 |
| Post | 1/4 by 1/4, through the middle | 16 |
| Corner | 1/2 each way | 8 |

## Pictures in the inventory

Java players are offered a small resource pack (about 1.5 MB) when they join. It shows each piece in its real shape
and texture. Players who say no can still do everything: pieces then borrow the nearest picture the game has, such
as a trapdoor for a panel, or the full block. Java versions older than 26.1.2 see those too.

Players download the pack from this plugin's releases, not from your server. To turn it off, set `resource-pack: false`.

Bedrock players get their own pictures through Geyser, whichever way that is set.

## Installing

It needs [Paper](https://papermc.io) 26.1.2 and Java 25, and no other plugins. To show pieces to Bedrock players, have
Geyser 2.13 or newer on the same server as a plugin: SmallBlocks finds it by itself. Put the jar in the server's
`plugins` folder and restart. To update, replace the old jar: pieces and settings are kept.

Download the jar from [Releases](../../releases). The [changelog](CHANGELOG.md) lists what each version changed.

## Using it

1. Put a full block (planks, stone, logs, wool, glass and so on) in a **stonecutter** and choose a piece.
2. Hold the piece and look at where you want it. Aim at the **middle** of a face to lay it flat, or near an **edge
   or corner** to put it there. The outline shows where it will go.
3. **Right-click** to place it. It's shortened to fit beside the pieces already in that space, in the gap you click.
4. **Left-click** a piece to take it back.

![In the game: a table made of a panel on a post, with the white outline showing where the next panel will go](docs/images/in-game.jpg)

*In the game: the white outline shows where the next panel will go.*

### Example: a table in one block

![Three steps: a panel at the top, strips under it as legs, and the finished table of five pieces](docs/images/table.png)

1. Place a **panel** against the top of the space.
2. Click near each corner of the floor below it with a **strip**. Each one is cut to fit under the panel.

Some more ideas:

| To make | Use |
| --- | --- |
| A chair | A slab for the seat and an upright panel for the back |
| A bookcase | Panels for the sides and shelves, then upright panels and covers in different colours as books |
| A window | A glass cover with strips round it |
| A rug or carpet | Covers on the floor |
| Skirting boards and shelves | Strips along the wall |

### Creative mode

`/smallblocks` opens a menu: click a block, then a piece, to get 64 of it. Add part of a name to see only those
blocks, such as `/smallblocks oak`. It doesn't open in survival, where pieces have to be cut.

### Permissions

Everyone has both of these unless you deny them in a permissions plugin.

| Permission | What it allows |
| --- | --- |
| `smallblocks.use` | Placing and breaking pieces |
| `smallblocks.menu` | Opening the `/smallblocks` menu in creative mode |

## Take care with these commands

Pieces are entities, not blocks, so commands that clear entities can delete them and commands that clear blocks
can miss them.

> [!WARNING]
> **`/killall all` (EssentialsX) and `/kill @e` delete every piece in the loaded world for good.** No items drop,
> and WorldEdit's `//undo` can't bring them back: only a backup can. To clear mobs, use `/killall mobs` or
> `/killall monsters`, which leave pieces alone.

| Command | What happens to pieces |
| --- | --- |
| `/killall all` | **All deleted** |
| `/kill @e`, `/kill @e[type=!player]` | **All deleted** |
| `/killall mobs`, `/killall monsters` | Kept |
| `//cut -e` | Deleted in the selection. `//undo` brings them back |
| `//cut`, `//set air` | Kept, left floating |
| `//set stone` | Kept, hidden inside the new blocks |
| `/remove all`, `/butcher -f` (WorldEdit) | Kept |
| `//copy -e`, then `//paste -e` | Copied |
| `//copy` without `-e` | Not copied |

More about WorldEdit:

- `-e` includes other entities in the selection too, such as item frames, armour stands and animals.
- `//rotate` works in quarter turns to the left or right. **`//flip`, and tipping pieces over with `//rotate`, don't work
  properly**: pieces end up in the wrong place in their space.
- Pasting onto a piece that's already there keeps the old one.

## Known limits

- Bedrock players see the 200 pieces nearest them (`bedrock-pieces` in the settings), and don't see the outline.
- A major Geyser update can stop Bedrock players seeing pieces until SmallBlocks is updated.
- A piece shows the whole block's texture squeezed to its size. Its picture in the inventory is cropped
  instead, so the two can look a little different.
- Pieces can't be turned back into blocks, and normal blocks can't share a space with them.
- Pieces are solid only near players. Animals and dropped items further away fall through them.
- A cover with no block behind it is solid to 1/4 of a block, not 1/8, to keep the server fast. So are strips that
  share a space with other pieces, such as table legs.
- Explosions and pistons don't move or break pieces.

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

## Licence

[GPL-3.0](LICENSE). You can use, change and share SmallBlocks, but if you share a changed version you must share its
source under the same licence.
