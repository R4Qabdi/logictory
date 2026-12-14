package com.logictory.ui.freeplay;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A level's INPUT/OUTPUT pins can be moved and wired, but not deleted, cut, copied or duplicated. */
class FixedPinsTest {

    /** Level-style board: pins A (id 1) and Y (id 2) plus an AND gate (id 3) wired A -> AND -> Y. */
    private static Circuit levelBoard() {
        Circuit circuit = new Circuit();
        Gate a = circuit.addGate(GateType.INPUT, 0, 0);
        Gate y = circuit.addGate(GateType.OUTPUT, 400, 0);
        Gate and = circuit.addGate(GateType.AND, 200, 0);
        circuit.connect(a.id(), and.id(), 0);
        circuit.connect(and.id(), y.id(), 0);
        return circuit;
    }

    private static CircuitCanvas lockedCanvas(Circuit circuit) {
        CircuitCanvas canvas = new CircuitCanvas(circuit);
        canvas.setFixedGates(Map.of(1, "A", 2, "Y"));
        return canvas;
    }

    private static List<Integer> ids(Circuit circuit) {
        return circuit.gates().stream().map(Gate::id).toList();
    }

    @Test
    void deleteAllKeepsThePinsButRemovesEverythingElse() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = levelBoard();
            CircuitCanvas canvas = lockedCanvas(circuit);

            canvas.selectAll();
            canvas.deleteSelection();

            assertEquals(List.of(1, 2), ids(circuit));
            assertTrue(circuit.wires().isEmpty());
        });
    }

    @Test
    void cutAndCopyLeaveThePinsOut() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = levelBoard();
            CircuitCanvas canvas = lockedCanvas(circuit);

            canvas.selectAll();
            CircuitState copied = canvas.selectedState();
            assertEquals(1, copied.gates().size());
            assertEquals(GateType.AND, copied.gates().get(0).type());

            canvas.cutSelection();
            assertEquals(List.of(1, 2), ids(circuit));

            canvas.pasteClipboardAt(null);
            assertEquals(3, circuit.gates().size());
            assertEquals(1, circuit.gates().stream().filter(g -> g.type() == GateType.AND).count());
        });
    }

    @Test
    void onlyPinsSelectedMeansNothingToCopyOrDelete() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = new Circuit();
            circuit.addGate(GateType.INPUT, 0, 0);
            circuit.addGate(GateType.OUTPUT, 400, 0);
            CircuitCanvas canvas = lockedCanvas(circuit);

            canvas.selectAll();
            assertFalse(canvas.hasGateSelection());
            assertNull(canvas.selectedState());
            canvas.copySelection();
            assertFalse(canvas.hasClipboard());
            canvas.deleteSelection();
            canvas.cutSelection();
            assertEquals(List.of(1, 2), ids(circuit));
        });
    }

    @Test
    void pastedSchematicsCannotAddPinsAndClearBoardKeepsThem() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = levelBoard();
            CircuitCanvas canvas = lockedCanvas(circuit);

            // A whole-board schematic from Sandbox still carries INPUT/OUTPUT gates.
            canvas.copyState(levelBoard().snapshot());
            canvas.pasteClipboardAt(null);
            assertEquals(2, circuit.gates().stream()
                    .filter(g -> g.type() == GateType.INPUT || g.type() == GateType.OUTPUT).count());

            canvas.clearBoard();
            assertEquals(List.of(1, 2), ids(circuit));
        });
    }

    @Test
    void schematicsSavedFromALevelExcludeThePins() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            CircuitCanvas canvas = lockedCanvas(levelBoard());
            CircuitState state = canvas.schematicState();
            assertEquals(1, state.gates().size());
            assertTrue(state.wires().isEmpty());
        });
    }

    @Test
    void sandboxBoardsAreUnrestricted() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = levelBoard();
            CircuitCanvas canvas = new CircuitCanvas(circuit);
            canvas.selectAll();
            canvas.deleteSelection();
            assertTrue(circuit.gates().isEmpty());
        });
    }
}
