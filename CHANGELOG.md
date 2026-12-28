# Changelog

## 1.3.0

- Bedrock players who join through Geyser see pieces in their real shape and texture, in the world, the inventory and
  the `/smallblocks` menu. They have nothing to install. It needs Geyser 2.13 or newer.
- Pieces are solid in the right place for Bedrock players.
- New setting `bedrock-pieces`: how many of the nearest pieces each Bedrock player sees, 200 to start with. `0` turns
  Bedrock support off.
- Strips are 1/8 of a block thick instead of 1/4, and one block makes 64. Strips already placed stay as they are, but
  breaking one gives a new thin strip, and strips you already have are placed as thin ones.

## 1.2.0

- Pieces have their own pictures in the inventory, the stonecutter and the `/smallblocks` menu, from a resource pack
  offered to Java players when they join. Pieces you already have get them too.
- Pieces no longer shimmer. Ones you already have lose it when you join or open the chest they're in, so they still
  stack with new ones.
- New setting `resource-pack`, on by default. Set it to `false` to stop offering the pack.

## 1.1.3

- Pieces brought back by WorldEdit's `//undo`, or added by `//paste -e`, are solid and breakable straight away.
- Pieces pasted after `//rotate` are solid where they look solid.
- Pasting onto pieces that are already there no longer leaves doubles.

## 1.1.2

- A piece goes in the gap you click. Before, a panel could fit on one side of a post but not the other.

## 1.1.1

- Pieces are solid in claims that keep monsters out, such as those with GPFlags' `NoMonsterSpawns`.
- Covers are solid.

## 1.1.0

- `/smallblocks` opens a menu for picking pieces in creative mode.

## 1.0.0

- First version: slabs, panels, covers, quarter blocks, strips, posts and corners that share a block space.
