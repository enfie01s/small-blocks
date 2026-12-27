package net.aristia.smallblocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;

/** A block space with pieces in it. */
final class Cell {
    final World world;
    final int x;
    final int y;
    final int z;
    final List<Piece> pieces = new ArrayList<>();
    /** Which sides have a full block that solid cubes may stick into. */
    boolean[] full = new boolean[Mesher.SIDES];
    /** The cubes that make this space solid, whether or not they're in the world right now. */
    List<Mesher.Cube> cubes = List.of();
    /** The cubes in the world, each by the seat its shulker sits on. */
    final Map<Mesher.Cube, ItemDisplay> seats = new HashMap<>();
    boolean active;
    /** Another plugin refused the cubes here, so they aren't tried again until something changes. */
    boolean refused;

    Cell(Block block) {
        world = block.getWorld();
        x = block.getX();
        y = block.getY();
        z = block.getZ();
    }

    Block block() {
        return world.getBlockAt(x, y, z);
    }

    List<Box> boxes() {
        return pieces.stream().map(Piece::box).toList();
    }

    double distanceSquared(double px, double py, double pz) {
        double dx = x + 0.5 - px;
        double dy = y + 0.5 - py;
        double dz = z + 0.5 - pz;
        return dx * dx + dy * dy + dz * dz;
    }
}
