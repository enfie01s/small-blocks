package net.aristia.smallblocks;

import java.util.Collection;

/** Works out where a piece goes from the point that was clicked. */
final class Placement {
    private static final double MIDDLE = Box.UNITS / 4.0;

    private Placement() {
    }

    /**
     * Clicking the middle of a face puts a piece flat against it; clicking near an edge or corner puts it there.
     *
     * @param axis the axis the clicked face points along
     * @param sign which way it points, 1 or -1
     * @param p the clicked point inside the target block space, in eighths
     */
    static Box aim(Shape shape, int axis, int sign, double[] p) {
        int a = (axis + 1) % 3;
        int b = (axis + 2) % 3;
        double u = p[a] - Box.UNITS / 2.0;
        double v = p[b] - Box.UNITS / 2.0;
        boolean middle = Math.abs(u) <= MIDDLE && Math.abs(v) <= MIDDLE;
        boolean corner = Math.abs(u) > MIDDLE && Math.abs(v) > MIDDLE;
        // The side of the face nearest the click, and the axis running alongside it.
        int near = Math.abs(u) >= Math.abs(v) ? a : b;
        int along = near == a ? b : a;
        double toward = near == a ? u : v;

        int[] min = {0, 0, 0};
        int[] max = {Box.UNITS, Box.UNITS, Box.UNITS};
        int t = shape.thickness;
        switch (shape.kind) {
            case FACE -> {
                if (middle) {
                    rest(min, max, axis, sign, p[axis], t);
                } else {
                    side(min, max, near, toward, t);
                }
            }
            case EDGE -> {
                if (corner) {
                    side(min, max, a, u, t);
                    side(min, max, b, v, t);
                } else {
                    rest(min, max, axis, sign, p[axis], t);
                    side(min, max, near, toward, t);
                }
            }
            case POST -> {
                if (middle) {
                    centre(min, max, a, t);
                    centre(min, max, b, t);
                } else {
                    rest(min, max, axis, sign, p[axis], t);
                    centre(min, max, along, t);
                }
            }
            case CORNER -> {
                rest(min, max, axis, sign, p[axis], t);
                side(min, max, a, u, t);
                side(min, max, b, v, t);
            }
        }
        return Box.of(min, max);
    }

    /**
     * Shortens a piece so it fits beside the ones already there, never making it thinner.
     *
     * @return the piece that fits, or null if there's no room
     */
    static Box fit(Shape shape, Box wanted, Collection<Box> taken) {
        Box box = wanted;
        while (true) {
            Box hit = null;
            for (Box other : taken) {
                if (box.overlaps(other)) {
                    hit = other;
                    break;
                }
            }
            if (hit == null) {
                return box;
            }
            Box best = null;
            for (int axis = 0; axis < 3; axis++) {
                if (wanted.maxs()[axis] - wanted.mins()[axis] != Box.UNITS) {
                    continue; // only full-length directions can be cut
                }
                best = larger(best, cut(box, axis, hit.maxs()[axis], box.maxs()[axis]));
                best = larger(best, cut(box, axis, box.mins()[axis], hit.mins()[axis]));
            }
            if (best == null) {
                return null;
            }
            box = best;
        }
    }

    private static Box cut(Box box, int axis, int from, int to) {
        if (from >= to) {
            return null;
        }
        int[] min = box.mins();
        int[] max = box.maxs();
        min[axis] = from;
        max[axis] = to;
        return Box.of(min, max);
    }

    private static Box larger(Box a, Box b) {
        return a == null || (b != null && b.volume() > a.volume()) ? b : a;
    }

    /** Rests on the clicked surface, which may be another piece part-way through the space. */
    private static void rest(int[] min, int[] max, int axis, int sign, double surface, int t) {
        int s = (int) Math.round(surface);
        int from = Math.clamp(sign > 0 ? s : s - t, 0, Box.UNITS - t);
        min[axis] = from;
        max[axis] = from + t;
    }

    private static void side(int[] min, int[] max, int axis, double toward, int t) {
        min[axis] = toward < 0 ? 0 : Box.UNITS - t;
        max[axis] = min[axis] + t;
    }

    private static void centre(int[] min, int[] max, int axis, int t) {
        min[axis] = (Box.UNITS - t) / 2;
        max[axis] = min[axis] + t;
    }
}
