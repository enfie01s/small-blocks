package net.aristia.smallblocks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Fills the solid pieces of a block space with as few cubes as possible, because only cubes can be made solid.
 * Cubes may overlap, and may stick into a full block next door, where nobody can touch the extra part.
 */
final class Mesher {
    /** A cube in eighths of a block, measured from the block space's lowest corner. */
    record Cube(int x, int y, int z, int size) {
    }

    /** Sides in the order of {@code full}: -x, +x, -y, +y, -z, +z. */
    static final int SIDES = 6;

    /** A panel in mid-air: fewer cubes than this aren't worth saving. */
    private static final int ENOUGH = 16;
    private static final int U = Box.UNITS;
    private static final int GRID = U * 3; // the space and its neighbours on every side

    private Mesher() {
    }

    /**
     * The cubes for a space. A cover away from any block would take 64 tiny ones, so when it saves cubes, covers
     * are made solid to twice their thickness instead: an eighth of a block that's barely noticeable.
     */
    static List<Cube> mesh(Collection<Box> solid, boolean[] full) {
        List<Cube> exact = fill(solid, full);
        if (exact.size() <= ENOUGH) {
            return exact;
        }
        List<Cube> thicker = fill(solid.stream().map(Mesher::thicken).toList(), full);
        return thicker.size() < exact.size() ? thicker : exact;
    }

    private static Box thicken(Box box) {
        int[] min = box.mins();
        int[] max = box.maxs();
        for (int axis = 0; axis < 3; axis++) {
            if (max[axis] - min[axis] == 1) {
                // Towards the lower side where there's room, so nobody floats above a cover.
                if (min[axis] > 0) {
                    min[axis]--;
                } else {
                    max[axis]++;
                }
            }
        }
        return Box.of(min, max);
    }

    private static List<Cube> fill(Collection<Box> solid, boolean[] full) {
        boolean[][][] left = new boolean[GRID][GRID][GRID];
        boolean[][][] allowed = new boolean[GRID][GRID][GRID];
        int remaining = 0;
        for (Box b : solid) {
            for (int x = b.x1(); x < b.x2(); x++) {
                for (int y = b.y1(); y < b.y2(); y++) {
                    for (int z = b.z1(); z < b.z2(); z++) {
                        if (!left[x + U][y + U][z + U]) {
                            left[x + U][y + U][z + U] = true;
                            allowed[x + U][y + U][z + U] = true;
                            remaining++;
                        }
                    }
                }
            }
        }
        List<Cube> cubes = new ArrayList<>();
        if (remaining == 0) {
            return cubes;
        }
        for (int side = 0; side < SIDES; side++) {
            if (full[side]) {
                int[] from = {U, U, U};
                from[side / 2] = side % 2 == 0 ? 0 : 2 * U;
                for (int x = 0; x < U; x++) {
                    for (int y = 0; y < U; y++) {
                        for (int z = 0; z < U; z++) {
                            allowed[from[0] + x][from[1] + y][from[2] + z] = true;
                        }
                    }
                }
            }
        }
        List<Cube> possible = possible(sums(allowed));
        while (remaining > 0) {
            int[][][] sums = sums(left);
            Cube best = null;
            int most = 0;
            for (Cube c : possible) {
                int gain = count(sums, c);
                if (gain > most) { // sizes ascend, so ties go to the smaller cube
                    most = gain;
                    best = c;
                }
            }
            for (int x = best.x; x < best.x + best.size; x++) {
                for (int y = best.y; y < best.y + best.size; y++) {
                    for (int z = best.z; z < best.z + best.size; z++) {
                        left[x][y][z] = false;
                    }
                }
            }
            remaining -= most;
            cubes.add(new Cube(best.x - U, best.y - U, best.z - U, best.size));
        }
        return cubes;
    }

    private static List<Cube> possible(int[][][] allowed) {
        List<Cube> found = new ArrayList<>();
        for (int size = 1; size <= U; size++) {
            for (int x = U - size + 1; x < 2 * U; x++) {
                for (int y = U - size + 1; y < 2 * U; y++) {
                    for (int z = U - size + 1; z < 2 * U; z++) {
                        Cube c = new Cube(x, y, z, size);
                        if (count(allowed, c) == size * size * size) {
                            found.add(c);
                        }
                    }
                }
            }
        }
        return found;
    }

    /** Running totals, so counting any cube takes eight lookups. */
    private static int[][][] sums(boolean[][][] cells) {
        int[][][] s = new int[GRID + 1][GRID + 1][GRID + 1];
        for (int x = 0; x < GRID; x++) {
            for (int y = 0; y < GRID; y++) {
                for (int z = 0; z < GRID; z++) {
                    s[x + 1][y + 1][z + 1] = (cells[x][y][z] ? 1 : 0)
                        + s[x][y + 1][z + 1] + s[x + 1][y][z + 1] + s[x + 1][y + 1][z]
                        - s[x][y][z + 1] - s[x][y + 1][z] - s[x + 1][y][z] + s[x][y][z];
                }
            }
        }
        return s;
    }

    private static int count(int[][][] s, Cube c) {
        int x = c.x;
        int y = c.y;
        int z = c.z;
        int X = x + c.size;
        int Y = y + c.size;
        int Z = z + c.size;
        return s[X][Y][Z] - s[x][Y][Z] - s[X][y][Z] - s[X][Y][z] + s[x][y][Z] + s[x][Y][z] + s[X][y][z] - s[x][y][z];
    }
}
