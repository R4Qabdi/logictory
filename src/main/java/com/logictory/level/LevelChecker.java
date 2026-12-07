package com.logictory.level;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitSimulator;
import com.logictory.game.Gate;
import com.logictory.game.GateType;

import java.util.List;

/** Checks a player's board against a level's goal truth table. */
public final class LevelChecker {
    /** {@link Result#failedMask()} value when no specific table row is to blame. */
    private static final int NO_ROW = -1;

    private LevelChecker() {
    }

    /**
     * Outcome of a check.
     *
     * @param solved     whether every goal row matched
     * @param message    explanation suitable for showing to the player
     * @param failedMask the first goal-table row that failed, or -1 if none applies
     */
    public record Result(boolean solved, String message, int failedMask) {
        static Result success() {
            return new Result(true, "All rows match.", NO_ROW);
        }

        static Result failure(String message, int failedMask) {
            return new Result(false, message, failedMask);
        }
    }

    /**
     * Drives the level's input gates through every goal-table row, simulating after each
     * one and comparing the output gates with the expected values. Stops at the first
     * mismatch. The input gates are always switched off again afterwards so the board
     * returns to a neutral state.
     *
     * @param inputIds  the level's input gates, ordered like {@link Level#inputLabels()}
     * @param outputIds the level's output gates, ordered like {@link Level#outputLabels()}
     */
    public static Result check(Circuit circuit, Level level, List<Integer> inputIds, List<Integer> outputIds) {
        if (!gatesMatch(circuit, inputIds, GateType.INPUT)) {
            return Result.failure("The level input gates are missing. Reset the level and try again.", NO_ROW);
        }
        if (!gatesMatch(circuit, outputIds, GateType.OUTPUT)) {
            return Result.failure("The level output gates are missing. Reset the level and try again.", NO_ROW);
        }

        try {
            for (int mask = 0; mask < level.rowCount(); mask++) {
                Result failure = checkRow(circuit, level, inputIds, outputIds, mask);
                if (failure != null) {
                    return failure;
                }
            }
            return Result.success();
        } finally {
            resetInputs(circuit, inputIds);
        }
    }

    /** Applies one table row and returns a failure, or {@code null} if the row matches. */
    private static Result checkRow(Circuit circuit, Level level, List<Integer> inputIds,
                                   List<Integer> outputIds, int mask) {
        for (int input = 0; input < inputIds.size(); input++) {
            circuit.gate(inputIds.get(input)).setOutput(level.inputValue(mask, input));
        }
        if (!CircuitSimulator.simulate(circuit)) {
            return Result.failure("The circuit does not settle. Check for a feedback loop.", mask);
        }
        for (int output = 0; output < outputIds.size(); output++) {
            boolean actual = circuit.gate(outputIds.get(output)).output();
            boolean expected = level.outputValue(mask, output);
            if (actual != expected) {
                return Result.failure(mismatchMessage(level, mask, output, expected, actual), mask);
            }
        }
        return null;
    }

    private static void resetInputs(Circuit circuit, List<Integer> inputIds) {
        for (int id : inputIds) {
            circuit.gate(id).setOutput(false);
        }
        CircuitSimulator.simulate(circuit);
    }

    /** Whether every id names an existing gate of the given type. */
    private static boolean gatesMatch(Circuit circuit, List<Integer> ids, GateType type) {
        for (int id : ids) {
            Gate gate = circuit.gate(id);
            if (gate == null || gate.type() != type) {
                return false;
            }
        }
        return true;
    }

    /** Builds e.g. {@code Row 3 (A=1, B=0): expected Y=1, got 0.} (rows are 1-based for players). */
    private static String mismatchMessage(Level level, int mask, int outputIndex,
                                          boolean expected, boolean actual) {
        StringBuilder inputs = new StringBuilder();
        for (int input = 0; input < level.inputCount(); input++) {
            if (input > 0) {
                inputs.append(", ");
            }
            inputs.append(level.inputLabels().get(input))
                    .append('=')
                    .append(bit(level.inputValue(mask, input)));
        }
        return "Row " + (mask + 1) + " (" + inputs + "): expected "
                + level.outputLabels().get(outputIndex) + "=" + bit(expected)
                + ", got " + bit(actual) + ".";
    }

    private static char bit(boolean value) {
        return value ? '1' : '0';
    }
}
