package com.logictory.ui.freeplay;

/**
 * How {@link WireRouter} shapes wires on the board.
 *
 * <p>The constant names are persisted in the preferences file, so they must not be renamed;
 * {@link #label()} is the user-facing text, which is also what {@link #toString()} returns so
 * the enum can be put straight into a combo box.</p>
 */
public enum WireStyle {
    /** Orthogonal (Manhattan) routing with right-angle corners. */
    SQUARE("Square"),
    /** Smooth cubic bezier curves. */
    BEZIER("Curved");

    private final String label;

    WireStyle(String label) {
        this.label = label;
    }

    /** Human-readable name shown in menus and combo boxes. */
    public String label() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
