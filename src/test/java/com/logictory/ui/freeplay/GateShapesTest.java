package com.logictory.ui.freeplay;

import com.logictory.game.Gate;
import com.logictory.game.GateType;
import org.junit.jupiter.api.Test;

import java.awt.Shape;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Geometry of the drawn gate symbols. */
class GateShapesTest {
    private static final Rectangle2D GATE = new Rectangle2D.Double(100, 200, Gate.WIDTH, Gate.HEIGHT);

    @Test
    void everySymbolFitsInsideItsGateBox() {
        Rectangle2D box = GateShapes.symbolBox(GATE.getX(), GATE.getY(), GATE.getWidth(), GATE.getHeight());
        assertTrue(GATE.contains(box));
        for (GateType type : GateType.values()) {
            Shape body = GateShapes.body(type, box);
            Rectangle2D bounds = body.getBounds2D();
            assertFalse(bounds.isEmpty(), type + " has an empty body");
            assertTrue(grow(box).contains(bounds), type + " body leaves its symbol box");
        }
    }

    @Test
    void onlyInvertingGatesHaveABubbleAndOnlyXorHasAnExtraArc() {
        Rectangle2D box = GateShapes.symbolBox(GATE.getX(), GATE.getY(), GATE.getWidth(), GATE.getHeight());
        for (GateType type : GateType.values()) {
            Point2D bubble = GateShapes.bubbleCenter(type, box);
            if (type.invertedOutput()) {
                assertNotNull(bubble, type.name());
                assertTrue(box.contains(bubble), type.name());
            } else {
                assertNull(bubble, type.name());
            }
            boolean xor = type == GateType.XOR || type == GateType.XNOR;
            assertTrue(xor == (GateShapes.extraArc(type, box) != null), type.name());
        }
    }

    @Test
    void leadsStayWithinTheGateBox() {
        Rectangle2D box = GateShapes.symbolBox(GATE.getX(), GATE.getY(), GATE.getWidth(), GATE.getHeight());
        for (GateType type : GateType.values()) {
            Gate gate = new Gate(1, type, (int) GATE.getX(), (int) GATE.getY());
            for (int i = 0; i < type.inputCount(); i++) {
                double end = GateShapes.inputLeadEnd(type, box, gate.inputPort(i).y);
                assertTrue(end >= GATE.getX() && end <= box.getCenterX(), type + " input lead " + end);
            }
            if (type.outputCount() > 0) {
                double start = GateShapes.outputLeadStart(type, box);
                assertTrue(start <= GATE.getMaxX() && start >= box.getCenterX(), type + " output lead");
            }
        }
    }

    /** Allows for curve control-point slack in getBounds2D. */
    private static Rectangle2D grow(Rectangle2D box) {
        return new Rectangle2D.Double(box.getX() - 0.5, box.getY() - 0.5, box.getWidth() + 1, box.getHeight() + 1);
    }
}
