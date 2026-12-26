package net.aristia.smallblocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlacementTest {
    private static final int Y = 1;

    private static Box onFloor(Shape shape, double x, double z) {
        return Placement.aim(shape, Y, 1, new double[] {x, 0, z});
    }

    @Test
    void middleOfAFaceLiesFlat() {
        assertEquals(new Box(0, 0, 0, 8, 2, 8), onFloor(Shape.PANEL, 4, 4));
        assertEquals(new Box(0, 0, 0, 8, 1, 8), onFloor(Shape.COVER, 5, 3));
        assertEquals(new Box(0, 6, 0, 8, 8, 8), Placement.aim(Shape.PANEL, Y, -1, new double[] {4, 8, 4}));
    }

    @Test
    void nearAnEdgeStandsUpThere() {
        assertEquals(new Box(0, 0, 0, 2, 8, 8), onFloor(Shape.PANEL, 0.5, 4));
        assertEquals(new Box(0, 0, 4, 8, 8, 8), onFloor(Shape.SLAB, 4, 7.5));
    }

    @Test
    void stripsPostsAndCorners() {
        assertEquals(new Box(6, 0, 0, 8, 2, 8), onFloor(Shape.STRIP, 7.5, 4));
        assertEquals(new Box(6, 0, 0, 8, 8, 2), onFloor(Shape.STRIP, 7.5, 0.5));
        assertEquals(new Box(4, 0, 0, 8, 4, 8), onFloor(Shape.QUARTER_BLOCK, 7.5, 4));
        assertEquals(new Box(3, 0, 3, 5, 8, 5), onFloor(Shape.POST, 4, 4));
        assertEquals(new Box(0, 0, 3, 8, 2, 5), onFloor(Shape.POST, 7.5, 4));
        assertEquals(new Box(0, 0, 4, 4, 4, 8), onFloor(Shape.CORNER, 1, 6));
    }

    @Test
    void restsOnAPiecePartWayUp() {
        assertEquals(new Box(0, 2, 0, 8, 4, 8), Placement.aim(Shape.PANEL, Y, 1, new double[] {4, 2, 4}));
    }

    @Test
    void shortensToFitButNeverThins() {
        Box floor = new Box(0, 0, 0, 8, 2, 8);
        assertEquals(new Box(0, 2, 0, 2, 8, 8), Placement.fit(Shape.PANEL, new Box(0, 0, 0, 2, 8, 8), List.of(floor)));
        assertNull(Placement.fit(Shape.PANEL, floor, List.of(floor)));
        assertNull(Placement.fit(Shape.CORNER, new Box(0, 0, 0, 4, 4, 4), List.of(floor)));
    }

    @Test
    void aTableFitsInOneSpace() {
        List<Box> pieces = new ArrayList<>(List.of(new Box(0, 6, 0, 8, 8, 8)));
        for (double[] at : new double[][] {{1, 1}, {7, 1}, {1, 7}, {7, 7}}) {
            Box leg = Placement.fit(Shape.STRIP, onFloor(Shape.STRIP, at[0], at[1]), pieces);
            assertEquals(6, leg.y2());
            pieces.add(leg);
        }
        assertEquals(5, pieces.size());
    }

    @Test
    void neverOverlapsWhateverIsClicked() {
        java.util.Random random = new java.util.Random(1);
        for (int round = 0; round < 300; round++) {
            List<Box> pieces = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                Shape shape = Shape.values()[random.nextInt(Shape.values().length)];
                double[] p = {random.nextDouble() * 8, random.nextDouble() * 8, random.nextDouble() * 8};
                Box box = Placement.fit(shape,
                    Placement.aim(shape, random.nextInt(3), random.nextBoolean() ? 1 : -1, p), pieces);
                if (box != null) {
                    pieces.forEach(other -> assertFalse(other.overlaps(box)));
                    pieces.add(box);
                }
            }
        }
    }

    @Test
    void everyShapeKeepsTheBlocksVolume() {
        for (Shape shape : Shape.values()) {
            assertEquals(512, shape.perBlock * onFloor(shape, 4, 4).volume(), shape.name());
        }
    }

    @Test
    void savedBoxesReadBack() {
        Box box = new Box(1, 2, 3, 4, 5, 6);
        assertEquals(box, Box.decode(box.encode()));
    }
}
