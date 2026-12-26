package net.aristia.smallblocks;

import java.util.Locale;

/** The pieces a block can be cut into. Thickness is in eighths of a block. */
public enum Shape {
    SLAB(Kind.FACE, 4, 2, true, "Slab"),
    PANEL(Kind.FACE, 2, 4, true, "Panel"),
    COVER(Kind.FACE, 1, 8, false, "Cover"),
    QUARTER_BLOCK(Kind.EDGE, 4, 4, true, "Quarter Block"),
    STRIP(Kind.EDGE, 2, 16, true, "Strip"),
    POST(Kind.POST, 2, 16, true, "Post"),
    CORNER(Kind.CORNER, 4, 8, true, "Corner");

    /** FACE lies against a side, EDGE runs along an edge, POST runs through the middle, CORNER sits in a corner. */
    enum Kind { FACE, EDGE, POST, CORNER }

    final Kind kind;
    final int thickness;
    /** How many come from one block: always the same volume as the block. */
    final int perBlock;
    final boolean solid;
    final String label;

    Shape(Kind kind, int thickness, int perBlock, boolean solid, String label) {
        this.kind = kind;
        this.thickness = thickness;
        this.perBlock = perBlock;
        this.solid = solid;
        this.label = label;
    }

    String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Shape byId(String id) {
        return valueOf(id.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
    }
}
