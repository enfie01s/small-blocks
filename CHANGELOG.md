# Changelog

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
