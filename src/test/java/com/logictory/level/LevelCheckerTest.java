package com.logictory.level;

import com.logictory.game.Circuit;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Grading of player circuits against level goal tables by {@link LevelChecker}. */
class LevelCheckerTest {

    @Test
    void acceptsACorrectBufferCircuit() {
        Circuit circuit = new Circuit();
        Gate input = circuit.addGate(GateType.INPUT, 0, 0);
        Gate output = circuit.addGate(GateType.OUTPUT, 200, 0);
        circuit.connect(input.id(), output.id(), 0);

        LevelChecker.Result result = LevelChecker.check(circuit,
                LevelCatalog.level(LevelCategory.BASIC, 1),
                List.of(input.id()), List.of(output.id()));

        assertTrue(result.solved(), result.message());
        assertFalse(circuit.gate(input.id()).output());
    }

    @Test
    void rejectsACircuitThatFailsAGoalRow() {
        // Unwired output stays 0, so the first failing row is A=1 (mask 1, shown as "Row 2").
        Circuit circuit = new Circuit();
        Gate input = circuit.addGate(GateType.INPUT, 0, 0);
        Gate output = circuit.addGate(GateType.OUTPUT, 200, 0);

        LevelChecker.Result result = LevelChecker.check(circuit,
                LevelCatalog.level(LevelCategory.BASIC, 1),
                List.of(input.id()), List.of(output.id()));

        assertFalse(result.solved());
        assertEquals(1, result.failedRow());
        assertTrue(result.message().contains("Row 2"), result.message());
        assertFalse(circuit.gate(input.id()).output());
    }

    @Test
    void acceptsACorrectAndCircuit() {
        Circuit circuit = new Circuit();
        Gate a = circuit.addGate(GateType.INPUT, 0, 0);
        Gate b = circuit.addGate(GateType.INPUT, 0, 100);
        Gate and = circuit.addGate(GateType.AND, 150, 50);
        Gate output = circuit.addGate(GateType.OUTPUT, 300, 50);
        circuit.connect(a.id(), and.id(), 0);
        circuit.connect(b.id(), and.id(), 1);
        circuit.connect(and.id(), output.id(), 0);

        LevelChecker.Result result = LevelChecker.check(circuit,
                LevelCatalog.level(LevelCategory.BASIC, 3),
                List.of(a.id(), b.id()), List.of(output.id()));

        assertTrue(result.solved(), result.message());
    }

    @Test
    void reportsMissingScaffoldGates() {
        Circuit circuit = new Circuit();
        Gate input = circuit.addGate(GateType.INPUT, 0, 0);
        Gate output = circuit.addGate(GateType.OUTPUT, 200, 0);

        LevelChecker.Result result = LevelChecker.check(circuit,
                LevelCatalog.level(LevelCategory.BASIC, 1),
                List.of(input.id()), List.of(999));

        assertFalse(result.solved());
        assertTrue(result.message().contains("missing"), result.message());
        assertEquals(-1, result.failedRow());
    }

    @Test
    void customLevelsOnlyCheckTheirListedRows() {
        // Only A=1,B=1 -> 1 and A=0,B=1 -> 0 are listed, so a plain wire from A passes
        // even though it is not an AND gate.
        Level partial = new Level(LevelCategory.CUSTOM, 0, "Partial", "", List.of("A", "B"), List.of("Y"),
                List.of(new GoalRow(0b11, 1), new GoalRow(0b01, 0)));
        Circuit circuit = new Circuit();
        circuit.restore(LevelBoard.startingState(partial));
        circuit.connect(1, 3, 0);

        LevelChecker.Result result = LevelChecker.check(circuit, partial,
                LevelBoard.inputIds(partial), LevelBoard.outputIds(partial));

        assertTrue(result.solved(), result.message());
    }

    @Test
    void failedRowIsTheDisplayIndexNotTheInputMask() {
        Level reversed = new Level(LevelCategory.CUSTOM, 0, "Reversed", "", List.of("A"), List.of("Y"),
                List.of(new GoalRow(1, 1), new GoalRow(0, 1)));
        Circuit circuit = new Circuit();
        circuit.restore(LevelBoard.startingState(reversed));
        circuit.connect(1, 2, 0);

        LevelChecker.Result result = LevelChecker.check(circuit, reversed,
                LevelBoard.inputIds(reversed), LevelBoard.outputIds(reversed));

        assertFalse(result.solved());
        assertEquals(1, result.failedRow());
        assertTrue(result.message().startsWith("Row 2 (A=0)"), result.message());
    }
}
