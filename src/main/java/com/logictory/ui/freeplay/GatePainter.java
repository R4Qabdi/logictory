package com.logictory.ui.freeplay;

import com.logictory.game.Gate;
import com.logictory.game.GateType;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Java2D rendering for gates, ports and the palette icons. No image assets required:
 * gates are drawn as classic logic symbols (see {@link GateShapes}) with a small name
 * label underneath, so they stay sharp at every zoom and follow the light/dark theme.
 *
 * <p>Gates are drawn in board (world) coordinates; the caller's {@link Graphics2D} already
 * carries the pan/zoom transform. Stroke widths are therefore divided by {@code zoom} so
 * outlines keep a constant on-screen thickness at every zoom level.</p>
 *
 * <p>The public colour accessors double as the shared theme for other screens.</p>
 */
public final class GatePainter {
    // ---- shared theme colours (read from the current theme on every call)
    public static Color bg() {
        return ThemeManager.palette().board();
    }

    public static Color gridMinor() {
        return ThemeManager.palette().gridMinor();
    }

    public static Color gridMajor() {
        return ThemeManager.palette().gridMajor();
    }

    public static Color wireOn() {
        return ThemeManager.palette().wireOn();
    }

    public static Color wireOff() {
        return ThemeManager.palette().wireOff();
    }

    public static Color accent() {
        return ThemeManager.palette().peachStrong();
    }

    public static Color text() {
        return ThemeManager.palette().text();
    }

    public static Color textDim() {
        return ThemeManager.palette().textDim();
    }

    public static Color border() {
        return ThemeManager.palette().border();
    }

    private static final Font LABEL_FONT = new Font("SansSerif", Font.BOLD, 9);
    private static final Font PIN_FONT = new Font("SansSerif", Font.BOLD, 10);
    private static final Font KNOB_FONT = new Font("SansSerif", Font.BOLD, 9);

    /** Arc diameter of the faint selection halo around a selected gate. */
    private static final int HALO_ARC = 16;
    /** Drop-shadow offset below/right of the symbol. */
    private static final double SHADOW_DX = 1.5;
    private static final double SHADOW_DY = 2.5;
    /** Halo alpha (0-255) behind a selected gate. */
    private static final int HALO_ALPHA = 46;
    /** Port circle radius, normal and while hovered. */
    private static final int PORT_RADIUS = 4;
    private static final int PORT_RADIUS_HOVER = 6;

    // ---- stroke widths (screen pixels; divided by zoom when used on the board)
    private static final double OUTLINE_WIDTH = 1.6;
    private static final double SELECTED_OUTLINE_WIDTH = 2.6;
    private static final double LEAD_WIDTH = 2.2;
    private static final double DETAIL_WIDTH = 1.2;
    private static final double ICON_OUTLINE_WIDTH = 1.3;
    private static final double GHOST_OUTLINE_WIDTH = 1.8;
    private static final double GHOST_DASH = 6;
    private static final double GHOST_GAP = 5;

    private GatePainter() {
    }

    /**
     * Paints a placed gate: selection halo, lead lines coloured by signal, the symbol
     * (shadow, body, outline, XOR arc, inversion bubble), state details for INPUT and
     * OUTPUT, and the small name label underneath.
     */
    public static void paintGate(Graphics2D g2, Gate gate, boolean selected, double zoom) {
        paintGate(g2, gate, selected, zoom, null);
    }

    /**
     * Same as {@link #paintGate(Graphics2D, Gate, boolean, double)}, but a non-null
     * {@code pinName} (a level's input/output name from its goal table) replaces the type
     * label, drawn larger and in the pin's colour, with a small lock to show it is fixed.
     */
    public static void paintGate(Graphics2D g2, Gate gate, boolean selected, double zoom, String pinName) {
        ThemePalette p = ThemeManager.palette();
        GateType type = gate.type();
        int x = gate.x();
        int y = gate.y();
        int w = Gate.WIDTH;
        int h = Gate.HEIGHT;
        Rectangle2D box = GateShapes.symbolBox(x, y, w, h);

        if (selected) {
            g2.setColor(ThemePalette.alpha(accent(), HALO_ALPHA));
            g2.fill(new RoundRectangle2D.Double(x - 2, y - 2, w + 4, h + 4, HALO_ARC, HALO_ARC));
        }

        paintLeads(g2, gate, box, zoom);

        Shape body = GateShapes.body(type, box);
        g2.setColor(p.shadow());
        g2.fill(AffineTransform.getTranslateInstance(SHADOW_DX, SHADOW_DY).createTransformedShape(body));
        paintSymbol(g2, type, box, body,
                type == GateType.OUTPUT && gate.output() ? p.mint() : bodyColor(type),
                selected ? accent() : borderColor(type),
                zoomedStroke(selected ? SELECTED_OUTLINE_WIDTH : OUTLINE_WIDTH, zoom));

        if (type == GateType.INPUT) {
            paintSwitchKnob(g2, box, gate.output(), zoom);
        } else if (type == GateType.OUTPUT && gate.output()) {
            paintLampGlow(g2, body);
        }

        Rectangle2D label = GateShapes.labelBox(x, y, w, h);
        if (pinName == null) {
            drawCenteredLabel(g2, type.label(), LABEL_FONT, p.textDim(),
                    label.getX(), label.getY(), label.getWidth(), label.getHeight());
        } else {
            paintPinName(g2, pinName, type, label);
        }
    }

    /** A level pin's table name in a small rounded tag under the symbol, plus a tiny lock. */
    private static void paintPinName(Graphics2D g2, String name, GateType type, Rectangle2D label) {
        ThemePalette p = ThemeManager.palette();
        g2.setFont(PIN_FONT);
        FontMetrics fm = g2.getFontMetrics();
        double lockW = 7;
        double gap = 3;
        double textW = fm.stringWidth(name);
        double tagW = textW + lockW + gap + 10;
        double tagH = fm.getHeight();
        double tagX = label.getCenterX() - tagW / 2;
        double tagY = label.getY() + (label.getHeight() - tagH) / 2 + 1;
        Color tint = type == GateType.INPUT ? p.inputBorder() : p.outputBorder();
        g2.setColor(type == GateType.INPUT ? p.inputBody() : p.outputBody());
        g2.fill(new RoundRectangle2D.Double(tagX, tagY, tagW, tagH, tagH, tagH));

        // Lock: a small body with a shackle above it.
        double lx = tagX + 5;
        double ly = tagY + tagH / 2 - 1;
        g2.setColor(tint);
        g2.setStroke(new BasicStroke(1f));
        g2.draw(new java.awt.geom.Arc2D.Double(lx + 1, ly - 4, lockW - 2, 6, 0, 180, java.awt.geom.Arc2D.OPEN));
        g2.fill(new RoundRectangle2D.Double(lx, ly, lockW, 5, 2, 2));

        g2.setColor(p.text());
        float textX = (float) (lx + lockW + gap);
        float textY = (float) (tagY + (tagH - fm.getHeight()) / 2 + fm.getAscent());
        g2.drawString(name, textX, textY);
    }

    /**
     * Paints the gate's input and output port circles.
     *
     * @param hoverInput  index of the input port under the cursor, or -1 for none
     * @param hoverOutput whether the output port is under the cursor
     */
    public static void paintPorts(Graphics2D g2, Gate gate, double zoom, int hoverInput, boolean hoverOutput) {
        g2.setStroke(zoomedStroke(DETAIL_WIDTH, zoom));
        for (int i = 0; i < gate.type().inputCount(); i++) {
            drawPort(g2, gate.inputPort(i), i == hoverInput);
        }
        if (gate.type().outputCount() > 0) {
            drawPort(g2, gate.outputPort(), hoverOutput);
        }
    }

    private static void drawPort(Graphics2D g2, Point center, boolean hovered) {
        int r = hovered ? PORT_RADIUS_HOVER : PORT_RADIUS;
        g2.setColor(ThemeManager.palette().port());
        g2.fillOval(center.x - r, center.y - r, r * 2, r * 2);
        g2.setColor(hovered ? accent() : ThemeManager.palette().lavenderStrong());
        g2.drawOval(center.x - r, center.y - r, r * 2, r * 2);
    }

    /** Paints the dashed placement preview shown while dragging a gate in from the palette. */
    public static void paintGhost(Graphics2D g2, GateType type, int x, int y, double zoom) {
        Rectangle2D box = GateShapes.symbolBox(x, y, Gate.WIDTH, Gate.HEIGHT);
        BasicStroke dashed = new BasicStroke((float) (GHOST_OUTLINE_WIDTH / zoom), BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND, 10f,
                new float[]{(float) (GHOST_DASH / zoom), (float) (GHOST_GAP / zoom)}, 0f);
        paintSymbol(g2, type, box, GateShapes.body(type, box), bodyColor(type), accent(), dashed);
        Rectangle2D label = GateShapes.labelBox(x, y, Gate.WIDTH, Gate.HEIGHT);
        drawCenteredLabel(g2, type.label(), LABEL_FONT, ThemeManager.palette().textDim(),
                label.getX(), label.getY(), label.getWidth(), label.getHeight());
    }

    /** Paints a small, unzoomed gate symbol in the given box (used by the palette). */
    public static void paintIcon(Graphics2D g2, GateType type, int x, int y, int w, int h) {
        Rectangle2D box = new Rectangle2D.Double(x + 4, y + 2, w - 8, h - 4);
        BasicStroke stroke = new BasicStroke((float) ICON_OUTLINE_WIDTH);
        // Short stubs either side hint at the pins.
        g2.setColor(ThemeManager.palette().wireOff());
        g2.setStroke(stroke);
        if (type.inputCount() > 0) {
            for (int i = 0; i < type.inputCount(); i++) {
                double py = y + h * (i + 1) / (double) (type.inputCount() + 1);
                g2.draw(new Line2D.Double(x, py, GateShapes.inputLeadEnd(type, box, py), py));
            }
        }
        if (type.outputCount() > 0) {
            g2.draw(new Line2D.Double(GateShapes.outputLeadStart(type, box), box.getCenterY(), x + w, box.getCenterY()));
        }
        paintSymbol(g2, type, box, GateShapes.body(type, box), bodyColor(type), borderColor(type), stroke);
        if (type == GateType.INPUT) {
            g2.setColor(ThemeManager.palette().wireOn());
            g2.fill(GateShapes.switchKnob(box, true));
        }
    }

    // ---------------------------------------------------------------- pieces

    /** Body fill, outline, XOR extra arc and inversion bubble. */
    private static void paintSymbol(Graphics2D g2, GateType type, Rectangle2D box, Shape body,
                                    Color fill, Color outline, BasicStroke stroke) {
        g2.setColor(fill);
        g2.fill(body);
        g2.setStroke(stroke);
        g2.setColor(outline);
        g2.draw(body);

        Shape arc = GateShapes.extraArc(type, box);
        if (arc != null) {
            g2.draw(arc);
        }

        Point2D bubble = GateShapes.bubbleCenter(type, box);
        if (bubble != null) {
            double d = GateShapes.bubbleDiameter(box);
            Ellipse2D circle = new Ellipse2D.Double(bubble.getX() - d / 2, bubble.getY() - d / 2, d, d);
            g2.setColor(fill);
            g2.fill(circle);
            g2.setColor(outline);
            g2.draw(circle);
        }
    }

    /** Lead lines from the ports to the symbol, mint when the signal on them is high. */
    private static void paintLeads(Graphics2D g2, Gate gate, Rectangle2D box, double zoom) {
        GateType type = gate.type();
        g2.setStroke(new BasicStroke((float) (LEAD_WIDTH / zoom), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < type.inputCount(); i++) {
            Point port = gate.inputPort(i);
            g2.setColor(gate.input(i) ? wireOn() : wireOff());
            g2.draw(new Line2D.Double(port.x, port.y, GateShapes.inputLeadEnd(type, box, port.y), port.y));
        }
        if (type.outputCount() > 0) {
            Point port = gate.outputPort();
            g2.setColor(gate.output() ? wireOn() : wireOff());
            g2.draw(new Line2D.Double(GateShapes.outputLeadStart(type, box), port.y, port.x, port.y));
        }
    }

    /** The INPUT switch knob: right and mint when on, left and muted when off, showing 1/0. */
    private static void paintSwitchKnob(Graphics2D g2, Rectangle2D box, boolean on, double zoom) {
        ThemePalette p = ThemeManager.palette();
        Ellipse2D knob = GateShapes.switchKnob(box, on);
        g2.setColor(on ? p.wireOn() : p.port());
        g2.fill(knob);
        g2.setStroke(zoomedStroke(DETAIL_WIDTH, zoom));
        g2.setColor(on ? p.wireOn() : p.inputBorder());
        g2.draw(knob);
        drawCenteredLabel(g2, on ? "1" : "0", KNOB_FONT, on ? p.onAccent() : p.textDim(),
                knob.getX(), knob.getY(), knob.getWidth(), knob.getHeight());
    }

    /** A soft mint glow over a lit OUTPUT lamp, plus a small highlight. */
    private static void paintLampGlow(Graphics2D g2, Shape lamp) {
        ThemePalette p = ThemeManager.palette();
        Rectangle2D bounds = lamp.getBounds2D();
        float radius = (float) (bounds.getWidth() * 0.9);
        g2.setPaint(new RadialGradientPaint(
                new Point2D.Double(bounds.getCenterX(), bounds.getCenterY()), radius,
                new float[]{0f, 1f},
                new Color[]{ThemePalette.alpha(p.wireOn(), 120), ThemePalette.alpha(p.wireOn(), 0)}));
        g2.fill(new Ellipse2D.Double(bounds.getCenterX() - radius, bounds.getCenterY() - radius,
                radius * 2, radius * 2));
        double d = bounds.getWidth() * 0.5;
        g2.setColor(p.wireOn());
        g2.fill(new Ellipse2D.Double(bounds.getCenterX() - d / 2, bounds.getCenterY() - d / 2, d, d));
        double s = bounds.getWidth() * 0.16;
        g2.setColor(ThemePalette.alpha(Color.WHITE, 170));
        g2.fill(new Ellipse2D.Double(bounds.getCenterX() - d / 4, bounds.getCenterY() - d / 4, s, s));
    }

    /** Draws {@code label} centred horizontally and vertically in the box (x, y, w, h). */
    private static void drawCenteredLabel(Graphics2D g2, String label, Font font, Color color,
                                          double x, double y, double w, double h) {
        g2.setColor(color);
        g2.setFont(font);
        FontMetrics fm = g2.getFontMetrics();
        float textX = (float) (x + (w - fm.stringWidth(label)) / 2);
        // Centre the line box, then move down to the baseline.
        float textY = (float) (y + (h - fm.getHeight()) / 2 + fm.getAscent());
        g2.drawString(label, textX, textY);
    }

    /** Solid stroke whose on-screen width stays {@code width} regardless of zoom. */
    private static BasicStroke zoomedStroke(double width, double zoom) {
        return new BasicStroke((float) (width / zoom), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    private static Color bodyColor(GateType type) {
        ThemePalette p = ThemeManager.palette();
        return switch (type) {
            case INPUT -> p.inputBody();
            case OUTPUT -> p.outputBody();
            default -> p.gateBody();
        };
    }

    private static Color borderColor(GateType type) {
        ThemePalette p = ThemeManager.palette();
        return switch (type) {
            case INPUT -> p.inputBorder();
            case OUTPUT -> p.outputBorder();
            default -> p.gateBorder();
        };
    }
}
