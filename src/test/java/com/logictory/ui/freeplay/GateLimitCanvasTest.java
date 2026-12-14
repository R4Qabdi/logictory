package com.logictory.ui.freeplay;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import com.logictory.level.GateLimits;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.Point;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The board refuses palette drops and pastes that would break a level's gate limits. */
class GateLimitCanvasTest {

    private static long count(Circuit circuit, GateType type) {
        return circuit.gates().stream().filter(gate -> gate.type() == type).count();
    }

    @Test
    void paletteDropsStopAtTheLimit() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = new Circuit();
            CircuitCanvas canvas = new CircuitCanvas(circuit);
            canvas.setSize(800, 600);
            AtomicReference<String> status = new AtomicReference<>("");
            canvas.setStatusSink(status::set);
            canvas.setGateLimits(GateLimits.of(Map.of(GateType.OR, 1)));
            assertEquals(1, canvas.remainingGates(GateType.OR));

            for (int i = 0; i < 2; i++) {
                canvas.beginPaletteDrag(GateType.OR, new Point(100, 100 + i * 80));
                canvas.endPaletteDrag(new Point(100, 100 + i * 80));
            }
            assertEquals(1, count(circuit, GateType.OR));
            assertEquals(0, canvas.remainingGates(GateType.OR));
            assertTrue(status.get().contains("No OR gates left"), status.get());
            assertEquals(Integer.MAX_VALUE, canvas.remainingGates(GateType.AND));
        });
    }

    @Test
    void lockedGatesCannotBeDragged() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = new Circuit();
            CircuitCanvas canvas = new CircuitCanvas(circuit);
            canvas.setSize(800, 600);
            AtomicReference<String> status = new AtomicReference<>("");
            canvas.setStatusSink(status::set);
            canvas.setGateLimits(GateLimits.only(GateType.NAND));
            assertTrue(!canvas.allowsGate(GateType.AND) && canvas.allowsGate(GateType.NAND));

            canvas.beginPaletteDrag(GateType.AND, new Point(100, 100));
            canvas.endPaletteDrag(new Point(100, 100));
            assertEquals(0, count(circuit, GateType.AND));
            assertTrue(status.get().contains("AND gates are not allowed"), status.get());

            // The palette still lists every gate; locked ones are just not draggable.
            GatePalette palette = new GatePalette(canvas, GateLimits.PLAYABLE);
            assertEquals(GateLimits.PLAYABLE.size(), java.util.Arrays.stream(palette.getComponents())
                    .filter(c -> c.getName() != null && c.getName().startsWith("palette-")).count());
        });
    }

    @Test
    void pastesThatExceedALimitAreRefusedWhole() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Circuit circuit = new Circuit();
            CircuitCanvas canvas = new CircuitCanvas(circuit);
            canvas.setGateLimits(GateLimits.of(Map.of(GateType.NAND, 2)));
            Circuit source = new Circuit();
            source.addGate(GateType.NAND, 0, 0);
            source.addGate(GateType.NAND, 0, 100);
            source.addGate(GateType.AND, 0, 200);
            CircuitState copied = source.snapshot();

            canvas.copyState(copied);
            canvas.pasteClipboardAt(new Point2D.Double(0, 0));
            assertEquals(2, count(circuit, GateType.NAND));
            assertEquals(1, count(circuit, GateType.AND));

            canvas.pasteClipboardAt(new Point2D.Double(300, 0));
            assertEquals(List.of(2L, 1L), List.of(count(circuit, GateType.NAND), count(circuit, GateType.AND)));
        });
    }
}
