package com.logictory.level;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.GateType;

import java.util.ArrayList;
import java.util.List;

/**
 * The fixed scaffold every level starts from: one INPUT gate per level input in a
 * column on the left and one OUTPUT gate per level output on the right.
 *
 * <p>Gate ids are deterministic (inputs first, then outputs, from 1), so a solution
 * saved from the board can later be re-checked with {@link #inputIds(Level)} and
 * {@link #outputIds(Level)} without storing the mapping.</p>
 */
public final class LevelBoard {
    private static final int INPUT_X = 90;
    private static final int FIRST_INPUT_Y = 90;
    private static final int OUTPUT_X = 650;
    private static final int FIRST_OUTPUT_Y = 110;
    private static final int GATE_SPACING_Y = 100;
    private static final int FIRST_GATE_ID = 1;

    private LevelBoard() {
    }

    /** An unwired board holding only the level's INPUT and OUTPUT gates. */
    public static CircuitState startingState(Level level) {
        List<CircuitState.GateState> gates = new ArrayList<>();
        int id = FIRST_GATE_ID;
        for (int i = 0; i < level.inputCount(); i++) {
            gates.add(new CircuitState.GateState(id++, GateType.INPUT,
                    INPUT_X, FIRST_INPUT_Y + i * GATE_SPACING_Y, false));
        }
        for (int i = 0; i < level.outputCount(); i++) {
            gates.add(new CircuitState.GateState(id++, GateType.OUTPUT,
                    OUTPUT_X, FIRST_OUTPUT_Y + i * GATE_SPACING_Y, false));
        }
        return new CircuitState(gates, List.of(), id);
    }

    /** Ids of the level's INPUT gates on a board built by {@link #startingState}, in label order. */
    public static List<Integer> inputIds(Level level) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < level.inputCount(); i++) {
            ids.add(FIRST_GATE_ID + i);
        }
        return List.copyOf(ids);
    }

    /** Ids of the level's OUTPUT gates on a board built by {@link #startingState}, in label order. */
    public static List<Integer> outputIds(Level level) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < level.outputCount(); i++) {
            ids.add(FIRST_GATE_ID + level.inputCount() + i);
        }
        return List.copyOf(ids);
    }

    /** Whether {@code solution} (a board snapshot) solves {@code level}. */
    public static boolean solves(Level level, CircuitState solution) {
        if (solution == null) {
            return false;
        }
        Circuit circuit = new Circuit();
        circuit.restore(solution);
        return LevelChecker.check(circuit, level, inputIds(level), outputIds(level)).solved();
    }
}
