package net.aristia.smallblocks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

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
     * Shortens a piece so it fits beside the ones already there, never making it thinner. Of the gaps it could go
     * in, it takes the one that was clicked, and fills as much of it as it can. Beside the corner of a piece, where
     * the click is in two equal gaps, it takes the one the click is furthest into.
     *
     * @param p the clicked point inside the block space, in eighths, just off the clicked surface
     * @return the piece that fits, or null if there's no room
     */
    static Box fit(Box wanted, double[] p, Collection<Box> taken) {
        List<Box> inTheWay = taken.stream().filter(wanted::overlaps).toList();
        if (inTheWay.isEmpty()) {
            return wanted;
        }
        List<List<int[]>> lengths = new ArrayList<>();
        for (int axis = 0; axis < 3; axis++) {
            lengths.add(lengths(wanted, axis, inTheWay));
        }
        Box best = null;
        double nearest = 0;
        double deepest = 0;
        for (int[] x : lengths.get(0)) {
            for (int[] y : lengths.get(1)) {
                for (int[] z : lengths.get(2)) {
                    Box box = new Box(x[0], y[0], z[0], x[1], y[1], z[1]);
                    // Only the directions it was cut in count: the others are the same for every choice.
                    double away = away(x, p[0]) + away(y, p[1]) + away(z, p[2]);
                    double depth = Math.min(depth(x, p[0]), Math.min(depth(y, p[1]), depth(z, p[2])));
                    boolean better = best == null || away < nearest - 1e-9
                        || (away < nearest + 1e-9 && (box.volume() > best.volume()
                            || (box.volume() == best.volume() && depth > deepest)));
                    if (better && inTheWay.stream().noneMatch(box::overlaps)) {
                        best = box;
                        nearest = away;
                        deepest = depth;
                    }
                }
            }
        }
        return best;
    }

    /** The stretches a piece could cover along an axis: only full-length directions can be cut. */
    private static List<int[]> lengths(Box wanted, int axis, List<Box> inTheWay) {
        int from = wanted.mins()[axis];
        int to = wanted.maxs()[axis];
        if (to - from != Box.UNITS) {
            return List.of(new int[] {from, to});
        }
        TreeSet<Integer> starts = new TreeSet<>(List.of(from));
        TreeSet<Integer> ends = new TreeSet<>(List.of(to));
        for (Box other : inTheWay) {
            starts.add(other.maxs()[axis]);
            ends.add(other.mins()[axis]);
        }
        List<int[]> lengths = new ArrayList<>();
        for (int start : starts) {
            for (int end : ends.tailSet(start, false)) {
                lengths.add(new int[] {start, end});
            }
        }
        return lengths;
    }

    private static double away(int[] length, double at) {
        return Math.max(0, Math.max(length[0] - at, at - length[1]));
    }

    /** How far a point is from the ends that were cut. */
    private static double depth(int[] length, double at) {
        return Math.min(length[0] == 0 ? Box.UNITS : at - length[0], length[1] == Box.UNITS ? Box.UNITS : length[1] - at);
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
