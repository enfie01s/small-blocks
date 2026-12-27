package net.aristia.smallblocks;

import java.util.List;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * What a player is looking at: a piece, a normal block, or neither.
 *
 * @param cell the space the piece is in, or null for a block
 * @param piece the piece, or null for a block
 * @param block the normal block, or null for a piece
 * @param axis the axis the face points along
 * @param sign which way it points
 */
record Aim(Cell cell, Piece piece, Block block, Vector point, int axis, int sign) {

    static Aim of(Player player, Pieces pieces) {
        AttributeInstance attribute = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double reach = attribute == null ? 4.5 : Math.min(attribute.getValue(), 8);
        Location eye = player.getEyeLocation();
        World world = player.getWorld();
        Vector direction = eye.getDirection();
        double[] from = {eye.getX(), eye.getY(), eye.getZ()};
        double[] to = {direction.getX(), direction.getY(), direction.getZ()};

        Aim best = null;
        double distance = reach;
        RayTraceResult hit = world.rayTraceBlocks(eye, direction, reach, FluidCollisionMode.NEVER, false);
        if (hit != null && hit.getHitBlock() != null && hit.getHitBlockFace() != null) {
            BlockFace face = hit.getHitBlockFace();
            int axis = face.getModX() != 0 ? 0 : face.getModY() != 0 ? 1 : 2;
            distance = hit.getHitPosition().distance(eye.toVector());
            best = new Aim(null, null, hit.getHitBlock(), hit.getHitPosition(), axis,
                face.getModX() + face.getModY() + face.getModZ());
        }
        int[] low = new int[3];
        int[] high = new int[3];
        for (int i = 0; i < 3; i++) {
            double end = from[i] + to[i] * distance;
            low[i] = (int) Math.floor(Math.min(from[i], end));
            high[i] = (int) Math.floor(Math.max(from[i], end));
        }
        for (int x = low[0]; x <= high[0]; x++) {
            for (int y = low[1]; y <= high[1]; y++) {
                for (int z = low[2]; z <= high[2]; z++) {
                    Cell cell = pieces.at(world.getBlockAt(x, y, z));
                    if (cell == null) {
                        continue;
                    }
                    for (Piece piece : cell.pieces) {
                        int[] min = piece.box().mins();
                        int[] max = piece.box().maxs();
                        double u = Box.UNITS;
                        Ray.Hit found = Ray.cast(from, to,
                            new double[] {x + min[0] / u, y + min[1] / u, z + min[2] / u},
                            new double[] {x + max[0] / u, y + max[1] / u, z + max[2] / u});
                        // A cover's face can be level with the block behind it: the piece wins.
                        if (found != null && found.distance() <= distance + 1e-6) {
                            distance = found.distance();
                            best = new Aim(cell, piece, null,
                                eye.toVector().add(direction.clone().multiply(distance)), found.axis(), found.sign());
                        }
                    }
                }
            }
        }
        return best;
    }

    /** Where a piece placed here would go, or null if it doesn't fit. */
    Spot spot(Shape shape, Pieces pieces) {
        Block target;
        if (block != null) {
            target = block.getRelative(axis == 0 ? sign : 0, axis == 1 ? sign : 0, axis == 2 ? sign : 0);
        } else {
            // The space just in front of the piece's face: usually its own.
            Vector ahead = point.clone();
            double step = sign * 0.01;
            ahead.add(new Vector(axis == 0 ? step : 0, axis == 1 ? step : 0, axis == 2 ? step : 0));
            target = cell.world.getBlockAt(ahead.getBlockX(), ahead.getBlockY(), ahead.getBlockZ());
        }
        if (target.getY() < target.getWorld().getMinHeight() || target.getY() >= target.getWorld().getMaxHeight()
            || !target.isEmpty()) {
            return null;
        }
        double[] inside = {
            Math.clamp((point.getX() - target.getX()) * Box.UNITS, 0, Box.UNITS),
            Math.clamp((point.getY() - target.getY()) * Box.UNITS, 0, Box.UNITS),
            Math.clamp((point.getZ() - target.getZ()) * Box.UNITS, 0, Box.UNITS)};
        Cell there = pieces.at(target);
        Box wanted = Placement.aim(shape, axis, sign, inside);
        inside[axis] += sign * 0.05;
        Box box = Placement.fit(wanted, inside, there == null ? List.of() : there.boxes());
        return box == null ? null : new Spot(target, box);
    }

    /** A block space and the box in it. */
    record Spot(Block block, Box box) {
    }
}
