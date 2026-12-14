package com.logictory.ui.freeplay;

import com.logictory.game.GateType;

import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Geometry of the classic logic-gate symbols, built in Java2D so they scale crisply.
 * Pure geometry: no colours and no painting (see {@link GatePainter}).
 *
 * <p>Every method works in a <em>symbol box</em> ({@code x, y, w, h}). For a gate placed
 * on the board, {@link #symbolBox} gives the box inside the gate's bounds, leaving room
 * for the lead lines on either side and the small name label underneath. Palette icons
 * pass their icon box directly.</p>
 */
public final class GateShapes {
    /** Fraction of the gate width left free on each side for lead lines. */
    private static final double LEAD_FRACTION = 0.15;
    /** Fraction of the gate height above the symbol. */
    private static final double TOP_FRACTION = 0.16;
    /** Fraction of the gate height taken by the symbol (the rest below holds the label). */
    private static final double SYMBOL_FRACTION = 0.68;
    /** Inversion bubble diameter as a fraction of the symbol height. */
    private static final double BUBBLE_FRACTION = 0.26;
    /** Gap between the XOR extra arc and the OR body, as a fraction of the symbol width. */
    private static final double XOR_GAP_FRACTION = 0.12;
    /** How far the OR back curve bulges inward, as a fraction of the body width. */
    private static final double OR_BACK_FRACTION = 0.25;
    /** Height of the NOT triangle relative to the symbol height. */
    private static final double NOT_HEIGHT_FRACTION = 0.85;
    /** Height of the INPUT switch pill relative to the symbol height. */
    private static final double SWITCH_HEIGHT_FRACTION = 0.62;

    private GateShapes() {
    }

    /** The symbol box inside a gate's bounds (x, y, w, h): leads at the sides, label below. */
    public static Rectangle2D symbolBox(double x, double y, double w, double h) {
        return new Rectangle2D.Double(x + w * LEAD_FRACTION, y + h * TOP_FRACTION,
                w * (1 - 2 * LEAD_FRACTION), h * SYMBOL_FRACTION);
    }

    /** The vertical band under the symbol where the name label goes. */
    public static Rectangle2D labelBox(double x, double y, double w, double h) {
        double top = y + h * (TOP_FRACTION + SYMBOL_FRACTION);
        return new Rectangle2D.Double(x, top, w, y + h - top);
    }

    /** The filled body of the symbol for {@code type}, inside the symbol box. */
    public static Shape body(GateType type, Rectangle2D box) {
        double x = box.getX();
        double y = box.getY();
        double h = box.getHeight();
        double w = bodyWidth(type, box);
        return switch (type) {
            case AND, NAND -> andBody(x, y, w, h);
            case OR, NOR -> orBody(x, y, w, h);
            case XOR, XNOR -> {
                double gap = box.getWidth() * XOR_GAP_FRACTION;
                yield orBody(x + gap, y, w - gap, h);
            }
            case NOT -> notBody(x, y, w, h);
            case INPUT -> switchBody(box);
            case OUTPUT -> lampBody(box);
        };
    }

    /** The extra back arc of XOR/XNOR (stroke only), or {@code null} for other types. */
    public static Shape extraArc(GateType type, Rectangle2D box) {
        if (type != GateType.XOR && type != GateType.XNOR) {
            return null;
        }
        double x = box.getX();
        double y = box.getY();
        double h = box.getHeight();
        double gap = box.getWidth() * XOR_GAP_FRACTION;
        double bulge = (bodyWidth(type, box) - gap) * OR_BACK_FRACTION;
        Path2D arc = new Path2D.Double();
        arc.moveTo(x, y);
        arc.quadTo(x + bulge * 2, y + h / 2, x, y + h);
        return arc;
    }

    /** Centre of the inversion bubble, or {@code null} for gates without one. */
    public static Point2D bubbleCenter(GateType type, Rectangle2D box) {
        if (!type.invertedOutput()) {
            return null;
        }
        double d = bubbleDiameter(box);
        return new Point2D.Double(box.getMaxX() - d / 2, box.getCenterY());
    }

    /** Diameter of the inversion bubble for this symbol box. */
    public static double bubbleDiameter(Rectangle2D box) {
        return box.getHeight() * BUBBLE_FRACTION;
    }

    /**
     * Where a horizontal input lead at height {@code portY} meets the symbol: the flat back
     * for AND/NOT, the curved back for OR, the extra arc for XOR, the lamp edge for OUTPUT.
     */
    public static double inputLeadEnd(GateType type, Rectangle2D box, double portY) {
        double x = box.getX();
        double h = box.getHeight();
        double t = Math.max(0, Math.min(1, (portY - box.getY()) / h));
        return switch (type) {
            // On the quadratic back curve the control point is at mid-height, so y is
            // linear in t and x(t) = 2 t (1 - t) * controlOffset.
            case OR, NOR -> x + 2 * t * (1 - t) * bodyWidth(type, box) * OR_BACK_FRACTION * 2;
            case XOR, XNOR -> {
                double gap = box.getWidth() * XOR_GAP_FRACTION;
                yield x + 2 * t * (1 - t) * (bodyWidth(type, box) - gap) * OR_BACK_FRACTION * 2;
            }
            case OUTPUT -> lampBody(box).getBounds2D().getX();
            // AND, NAND and NOT have a flat back at the left edge of the box.
            default -> x;
        };
    }

    /** Where the output lead starts: the tip of the body or the right edge of the bubble. */
    public static double outputLeadStart(GateType type, Rectangle2D box) {
        if (type == GateType.INPUT) {
            return switchBody(box).getBounds2D().getMaxX();
        }
        return box.getMaxX();
    }

    /** The INPUT switch knob, on the right when {@code on}. */
    public static Ellipse2D switchKnob(Rectangle2D box, boolean on) {
        Rectangle2D pill = switchBody(box).getBounds2D();
        double inset = pill.getHeight() * 0.14;
        double d = pill.getHeight() - inset * 2;
        double kx = on ? pill.getMaxX() - inset - d : pill.getX() + inset;
        return new Ellipse2D.Double(kx, pill.getY() + inset, d, d);
    }

    // ---------------------------------------------------------------- shapes

    /** Body width: the symbol box width minus room for the inversion bubble. */
    private static double bodyWidth(GateType type, Rectangle2D box) {
        return box.getWidth() - (type.invertedOutput() ? bubbleDiameter(box) : 0);
    }

    /** Flat back, straight top and bottom, semicircular front. */
    private static Shape andBody(double x, double y, double w, double h) {
        double r = Math.min(h / 2, w);
        Path2D path = new Path2D.Double();
        path.moveTo(x, y);
        path.lineTo(x + w - r, y);
        path.append(new Arc2D.Double(x + w - 2 * r, y, 2 * r, h, 90, -180, Arc2D.OPEN), true);
        path.lineTo(x, y + h);
        path.closePath();
        return path;
    }

    /** Concave back curve, two outer curves meeting at a point. */
    private static Shape orBody(double x, double y, double w, double h) {
        double back = w * OR_BACK_FRACTION;
        Path2D path = new Path2D.Double();
        path.moveTo(x, y);
        path.quadTo(x + w * 0.6, y, x + w, y + h / 2);
        path.quadTo(x + w * 0.6, y + h, x, y + h);
        path.quadTo(x + back * 2, y + h / 2, x, y);
        path.closePath();
        return path;
    }

    /** A right-pointing triangle, slightly shorter than the symbol box. */
    private static Shape notBody(double x, double y, double w, double h) {
        double inset = h * (1 - NOT_HEIGHT_FRACTION) / 2;
        Path2D path = new Path2D.Double();
        path.moveTo(x, y + inset);
        path.lineTo(x + w, y + h / 2);
        path.lineTo(x, y + h - inset);
        path.closePath();
        return path;
    }

    /** INPUT: a rounded toggle-switch pill, vertically centred. */
    private static RoundRectangle2D switchBody(Rectangle2D box) {
        double ph = box.getHeight() * SWITCH_HEIGHT_FRACTION;
        double pw = Math.min(box.getWidth(), ph * 2.1);
        double px = box.getX() + (box.getWidth() - pw) / 2;
        double py = box.getCenterY() - ph / 2;
        return new RoundRectangle2D.Double(px, py, pw, ph, ph, ph);
    }

    /** OUTPUT: a round lamp, centred in the box. */
    private static Ellipse2D lampBody(Rectangle2D box) {
        double d = Math.min(box.getWidth(), box.getHeight());
        return new Ellipse2D.Double(box.getCenterX() - d / 2, box.getCenterY() - d / 2, d, d);
    }
}
