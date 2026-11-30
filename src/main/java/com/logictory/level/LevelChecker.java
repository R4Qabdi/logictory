package com.logictory.level;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitSimulator;
import com.logictory.game.Gate;
import com.logictory.game.GateType;

import java.util.List;

/** Checks a player's board against a level's goal truth table. */
public final class LevelChecker {
    private LevelChecker() {
    }

    public record Result(boolean solved, String message, int failedMask) {
        static Result success() {
            return new Result(true, "All rows match.", -1);
        }

        static Result failure(String message, int failedMask) {
            return new Result(false, message, failedMask);
        }
    }

    /**
     * @param inputIds  the level's input gates, ordered like {@link Level#inputLabels()}
     * @param outputIds the level's output gates, ordered like {@link Level#outputLabels()}
     */
    public static Result check(Circuit circuit, Level level, List<Integer> inputIds, List<Integer> outputIds) {
        if (!gatesMatch(circuit, inputIds, GateType.INPUT)) {
            return Result.failure("The level input gates are missing. Reset the level and try again.", -1);
        }
        if (!gatesMatch(circuit, outputIds, GateType.OUTPUT)) {
            return Result.failure("The level output gates are missing. Reset the level and try again.", -1);
        }

        try {
            for (int mask = 0; mask < level.rowCount(); mask++) {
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
            }
            return Result.success();
        } finally {
            for (int id : inputIds) {
                circuit.gate(id).setOutput(false);
            }
            CircuitSimulator.simulate(circuit);
        }
    }

    private static boolean gatesMatch(Circuit circuit, List<Integer> ids, GateType type) {
        for (int id : ids) {
            Gate gate = circuit.gate(id);
            if (gate == null || gate.type() != type) {
                return false;
            }
        }
        return true;
    }

    private static String mismatchMessage(Level level, int mask, int outputIndex,
                                          boolean expected, boolean actual) {
        StringBuilder inputs = new StringBuilder();
        for (int input = 0; input < level.inputCount(); input++) {
            if (input > 0) {
                inputs.append(", ");
            }
            inputs.append(level.inputLabels().get(input))
                    .append('=')
                    .append(level.inputValue(mask, input) ? '1' : '0');
        }
        return "Row " + (mask + 1) + " (" + inputs + "): expected "
                + level.outputLabels().get(outputIndex) + "=" + (expected ? '1' : '0')
                + ", got " + (actual ? '1' : '0') + ".";
    }
}
