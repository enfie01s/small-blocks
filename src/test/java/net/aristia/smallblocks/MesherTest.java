package net.aristia.smallblocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class MesherTest {
    private static final boolean[] NONE = new boolean[6];
    private static final boolean[] FLOOR = {false, false, true, false, false, false};
    private static final Box PANEL = new Box(0, 0, 0, 8, 2, 8);

    @Test
    void aPanelOnABlockNeedsOneCube() {
        assertEquals(List.of(new Mesher.Cube(0, -6, 0, 8)), Mesher.mesh(List.of(PANEL), FLOOR));
    }

    @Test
    void piecesInMidAir() {
        assertEquals(16, Mesher.mesh(List.of(PANEL), NONE).size());
        assertEquals(4, Mesher.mesh(List.of(new Box(0, 0, 0, 8, 4, 8)), NONE).size());
        assertEquals(4, Mesher.mesh(List.of(new Box(3, 0, 3, 5, 8, 5)), NONE).size());
        assertEquals(1, Mesher.mesh(List.of(new Box(0, 0, 0, 4, 4, 4)), NONE).size());
        assertEquals(0, Mesher.mesh(List.of(), FLOOR).size());
    }

    @Test
    void coversTakeFewCubes() {
        assertEquals(1, Mesher.mesh(List.of(new Box(0, 0, 0, 8, 1, 8)), FLOOR).size());
        assertEquals(16, Mesher.mesh(List.of(new Box(0, 0, 0, 1, 8, 8)), NONE).size());
    }

    @Test
    void coversExactlyTheSolidPartOfTheSpace() {
        List<Box> pieces = List.of(PANEL, new Box(0, 2, 0, 2, 8, 8), new Box(6, 3, 6, 8, 8, 8));
        for (boolean[] full : List.of(NONE, FLOOR, new boolean[] {true, true, true, true, true, true})) {
            List<Mesher.Cube> cubes = Mesher.mesh(pieces, full);
            for (int x = 0; x < 8; x++) {
                for (int y = 0; y < 8; y++) {
                    for (int z = 0; z < 8; z++) {
                        Box unit = new Box(x, y, z, x + 1, y + 1, z + 1);
                        boolean solid = pieces.stream().anyMatch(unit::overlaps);
                        int fx = x;
                        int fy = y;
                        int fz = z;
                        boolean filled = cubes.stream().anyMatch(c -> fx >= c.x() && fx < c.x() + c.size()
                            && fy >= c.y() && fy < c.y() + c.size() && fz >= c.z() && fz < c.z() + c.size());
                        assertEquals(solid, filled, x + "," + y + "," + z);
                    }
                }
            }
        }
    }

    @Test
    void staysOutOfOpenNeighbours() {
        for (Mesher.Cube c : Mesher.mesh(List.of(PANEL), NONE)) {
            assertTrue(c.x() >= 0 && c.y() >= 0 && c.z() >= 0);
            assertTrue(c.x() + c.size() <= 8 && c.y() + c.size() <= 2 && c.z() + c.size() <= 8);
        }
    }
}
