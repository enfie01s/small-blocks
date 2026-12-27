package net.aristia.smallblocks;

/** A box inside one block space, in eighths of a block (0 to 8 on each axis; axis 0 is x, 1 is y, 2 is z). */
public record Box(int x1, int y1, int z1, int x2, int y2, int z2) {
    public static final int UNITS = 8;

    public Box {
        if (x1 < 0 || y1 < 0 || z1 < 0 || x2 > UNITS || y2 > UNITS || z2 > UNITS || x1 >= x2 || y1 >= y2 || z1 >= z2) {
            throw new IllegalArgumentException("Bad box " + x1 + "," + y1 + "," + z1 + "," + x2 + "," + y2 + "," + z2);
        }
    }

    static Box of(int[] min, int[] max) {
        return new Box(min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    int[] mins() {
        return new int[] {x1, y1, z1};
    }

    int[] maxs() {
        return new int[] {x2, y2, z2};
    }

    int volume() {
        return (x2 - x1) * (y2 - y1) * (z2 - z1);
    }

    boolean overlaps(Box o) {
        return x1 < o.x2 && o.x1 < x2 && y1 < o.y2 && o.y1 < y2 && z1 < o.z2 && o.z1 < z2;
    }

    /** This box after turning the block space clockwise, seen from above, in quarter turns. */
    Box turned(int quarters) {
        Box box = this;
        for (int i = Math.floorMod(quarters, 4); i > 0; i--) {
            box = new Box(UNITS - box.z2, box.y1, box.x1, UNITS - box.z1, box.y2, box.x2);
        }
        return box;
    }

    String encode() {
        return x1 + "," + y1 + "," + z1 + "," + x2 + "," + y2 + "," + z2;
    }

    static Box decode(String text) {
        String[] p = text.split(",");
        if (p.length != 6) {
            throw new IllegalArgumentException("Bad box " + text);
        }
        int[] n = new int[6];
        for (int i = 0; i < 6; i++) {
            n[i] = Integer.parseInt(p[i]);
        }
        return new Box(n[0], n[1], n[2], n[3], n[4], n[5]);
    }
}
