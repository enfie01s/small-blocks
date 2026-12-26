package net.aristia.smallblocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class RayTest {
    private static final double[] MIN = {0, 0, 0};
    private static final double[] MAX = {1, 1, 1};

    @Test
    void findsTheFaceInFront() {
        assertEquals(new Ray.Hit(2, 1, 1), Ray.cast(new double[] {.5, 3, .5}, new double[] {0, -1, 0}, MIN, MAX));
        assertEquals(new Ray.Hit(1, 0, -1), Ray.cast(new double[] {-1, .5, .5}, new double[] {1, 0, 0}, MIN, MAX));
    }

    @Test
    void missesAndInside() {
        assertNull(Ray.cast(new double[] {.5, 3, .5}, new double[] {0, 1, 0}, MIN, MAX));
        assertNull(Ray.cast(new double[] {2, 3, .5}, new double[] {0, -1, 0}, MIN, MAX));
        assertNull(Ray.cast(new double[] {.5, .5, .5}, new double[] {0, -1, 0}, MIN, MAX));
    }
}
