package com.logictory.game;

/**
 * The kinds of gate available on the board, with their port counts and labels.
 * {@link #INPUT} is a user-toggled source and {@link #OUTPUT} a sink that displays
 * the value it receives; the rest are standard logic gates.
 */
public enum GateType {
    INPUT(0, 1, "IN"),
    OUTPUT(1, 0, "OUT"),
    NOT(1, 1, "NOT"),
    AND(2, 1, "AND"),
    OR(2, 1, "OR"),
    NAND(2, 1, "NAND"),
    NOR(2, 1, "NOR"),
    XOR(2, 1, "XOR"),
    XNOR(2, 1, "XNOR");

    private final int inputCount;
    private final int outputCount;
    private final String label;

    GateType(int inputCount, int outputCount, String label) {
        this.inputCount = inputCount;
        this.outputCount = outputCount;
        this.label = label;
    }

    /** Number of input ports. */
    public int inputCount() {
        return inputCount;
    }

    /** Number of output ports (0 or 1). */
    public int outputCount() {
        return outputCount;
    }

    /** Short label painted inside the gate body. */
    public String label() {
        return label;
    }

    /** Readable name used in the palette and status bar. */
    public String displayName() {
        return switch (this) {
            case INPUT -> "Input";
            case OUTPUT -> "Output";
            default -> name();
        };
    }

    /** Whether the gate symbol carries an inversion bubble on its output. */
    public boolean invertedOutput() {
        return switch (this) {
            case NOT, NAND, NOR, XNOR -> true;
            default -> false;
        };
    }
}
