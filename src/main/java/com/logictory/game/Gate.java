package com.logictory.game;

import java.awt.Point;

/**
 * A single logic gate on the board: its identity, type, position and the most recent
 * simulated input and output values.
 */
public final class Gate {
    /** Width of every gate body in board pixels. */
    public static final int WIDTH = 78;
    /** Height of every gate body in board pixels. */
    public static final int HEIGHT = 56;

    private final int id;
    private final GateType type;
    private int x;
    private int y;
    private final boolean[] inputs;
    private boolean output;

    /** Creates a gate whose top-left corner is at ({@code x}, {@code y}), with all signals low. */
    public Gate(int id, GateType type, int x, int y) {
        this.id = id;
        this.type = type;
        this.x = x;
        this.y = y;
        this.inputs = new boolean[type.inputCount()];
    }

    /** Unique id within the owning circuit. */
    public int id() {
        return id;
    }

    public GateType type() {
        return type;
    }

    /** Left edge in board coordinates. */
    public int x() {
        return x;
    }

    /** Top edge in board coordinates. */
    public int y() {
        return y;
    }

    /** Current output value; for input gates this is the user-set value. */
    public boolean output() {
        return output;
    }

    /** Moves the gate's top-left corner to the given board position. */
    public void moveTo(int x, int y) {
        this.x = x;
        this.y = y;
    }

    public void setOutput(boolean output) {
        this.output = output;
    }

    /** Value currently seen on input port {@code index}. */
    public boolean input(int index) {
        return inputs[index];
    }

    /** A copy of all input values, indexed by port. */
    public boolean[] inputs() {
        return inputs.clone();
    }

    /** Copies as many values as fit into the input ports; extra values are ignored. */
    public void setInputs(boolean[] values) {
        System.arraycopy(values, 0, inputs, 0, Math.min(values.length, inputs.length));
    }

    public void setInput(int index, boolean value) {
        inputs[index] = value;
    }

    /** Board position of input port {@code index}; ports are spread evenly down the left edge. */
    public Point inputPort(int index) {
        int count = inputs.length;
        return new Point(x, y + HEIGHT * (index + 1) / (count + 1));
    }

    /** Board position of the output port, centred on the right edge. */
    public Point outputPort() {
        return new Point(x + WIDTH, y + HEIGHT / 2);
    }
}
