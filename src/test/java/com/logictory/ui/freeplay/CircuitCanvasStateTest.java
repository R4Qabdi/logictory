package com.logictory.ui.freeplay;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.geom.Point2D;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the non-visual state handling of {@link CircuitCanvas}: selection snapshots, schematic
 * loading with undo, and the clipboard. No mouse events are simulated; each test drives the
 * public (or package-private) API on the Swing event thread, as the canvas expects.
 */
class CircuitCanvasStateTest {

    /** Builds the smallest useful circuit: an INPUT at (0,0) wired to an OUTPUT at (200,0). */
    private static Circuit inputWiredToOutput() {
        Circuit circuit = new Circuit();
        Gate input = circuit.addGate(GateType.INPUT, 0, 0);
        Gate output = circuit.addGate(GateType.OUTPUT, 200, 0);
        circuit.connect(input.id(), output.id(), 0);
        return circuit;
    }

    @Test
    void selectedStateContainsSelectedGatesAndTheirInternalWires() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            CircuitCanvas canvas = new CircuitCanvas(inputWiredToOutput());

            canvas.selectAll();
            CircuitState state = canvas.selectedState();

            assertEquals(2, state.gates().size());
            assertEquals(1, state.wires().size());
            // Gate ids are 1 and 2, so the next free id is one past the highest selected id.
            assertEquals(3, state.nextId());
        });
    }

    @Test
    void loadStateReplacesTheBoardAndCanBeUndone() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = inputWiredToOutput();
            circuit.gates().get(0).setOutput(true);
            CircuitCanvas canvas = new CircuitCanvas(circuit);
            canvas.selectAll();
            CircuitState saved = canvas.selectedState();

            canvas.clearBoard();
            assertTrue(circuit.gates().isEmpty());

            canvas.loadState(saved);
            assertEquals(2, circuit.gates().size());
            assertEquals(1, circuit.wires().size());
            assertTrue(canvas.canUndo());

            // Undo goes back to the cleared board, not past it: loading is its own undo step.
            canvas.undo();
            assertTrue(circuit.gates().isEmpty());
        });
    }

    @Test
    void schematicStateUsesWholeBoardWhenNothingIsSelected() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = inputWiredToOutput();
            CircuitCanvas canvas = new CircuitCanvas(circuit);

            assertEquals(circuit.snapshot(), canvas.schematicState());
        });
    }

    @Test
    void copiedSchematicCanBePastedOntoTheBoard() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit target = new Circuit();
            CircuitCanvas canvas = new CircuitCanvas(target);

            canvas.copyState(inputWiredToOutput().snapshot());
            canvas.pasteClipboard();

            assertEquals(2, target.gates().size());
            assertEquals(1, target.wires().size());
            // Pasting does not consume the clipboard.
            assertTrue(canvas.hasClipboard());
        });
    }

    @Test
    void copiedGatesArePastedCenteredAtTheCursor() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit target = new Circuit();
            CircuitCanvas canvas = new CircuitCanvas(target);

            canvas.copyState(inputWiredToOutput().snapshot());
            canvas.pasteClipboardAt(new Point2D.Double(300, 225));

            // Group bounds are (0,0)-(278,56), centre (139,28); offset (161,197) snaps
            // the first gate to (160,200) and the second, 200 to the right, to x=360.
            assertEquals(2, target.gates().size());
            assertEquals(160, target.gates().get(0).x());
            assertEquals(200, target.gates().get(0).y());
            assertEquals(360, target.gates().get(1).x());
            assertEquals(1, target.wires().size());
        });
    }

    @Test
    void pastedGatesDoNotOverwriteExistingOnBoard() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit target = new Circuit();
            // Occupies ids 1 and 2, the same ids the clipboard gates carry.
            target.addGate(GateType.INPUT, 100, 100);
            target.addGate(GateType.OUTPUT, 300, 100);
            CircuitCanvas canvas = new CircuitCanvas(target);

            canvas.copyState(inputWiredToOutput().snapshot());
            canvas.pasteClipboard();

            assertEquals(4, target.gates().size());
            assertEquals(2, target.gates().stream()
                    .filter(gate -> gate.type() == GateType.INPUT).count());
            assertEquals(2, target.gates().stream()
                    .filter(gate -> gate.type() == GateType.OUTPUT).count());
        });
    }
}
