package net.aristia.smallblocks;

/** Where a line of sight meets a box. */
final class Ray {
    /** Distance along the ray, and the face it meets: the axis it points along and which way. */
    record Hit(double distance, int axis, int sign) {
    }

    private Ray() {
    }

    static Hit cast(double[] from, double[] direction, double[] min, double[] max) {
        double enter = 0;
        double leave = Double.POSITIVE_INFINITY;
        int axis = -1;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(direction[i]) < 1e-9) {
                if (from[i] < min[i] || from[i] > max[i]) {
                    return null;
                }
                continue;
            }
            double t1 = (min[i] - from[i]) / direction[i];
            double t2 = (max[i] - from[i]) / direction[i];
            if (Math.min(t1, t2) > enter) {
                enter = Math.min(t1, t2);
                axis = i;
            }
            leave = Math.min(leave, Math.max(t1, t2));
        }
        // axis < 0: the ray starts inside the box.
        return axis < 0 || enter > leave ? null : new Hit(enter, axis, direction[axis] > 0 ? -1 : 1);
    }
}
