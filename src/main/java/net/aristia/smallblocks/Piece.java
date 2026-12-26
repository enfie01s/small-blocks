package net.aristia.smallblocks;

import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;

/** One placed piece and the display that shows it. */
record Piece(Shape shape, Material material, Box box, BlockDisplay display) {
}
