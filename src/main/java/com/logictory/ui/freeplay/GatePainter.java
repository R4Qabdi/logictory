package com.logictory.ui.freeplay;

import com.logictory.game.Gate;
import com.logictory.game.GateType;
import com.logictory.ui.PastelPalette;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;

/**
 * Java2D rendering for gates, ports and the palette icons. No image assets required.
 *
 * <p>Gates are drawn in board (world) coordinates; the caller's {@link Graphics2D} already
 * carries the pan/zoom transform. Stroke widths are therefore divided by {@code zoom} so
 * outlines keep a constant on-screen thickness at every zoom level.</p>
 *
 * <p>The public colour constants double as the shared theme for other screens.</p>
 */
public final class GatePainter {
    // ---- shared theme colours (used across the UI)
    public static final Color BG = new Color(0xf7f5fa);
    public static final Color GRID_MINOR = new Color(0xeeeaf4);
    public static final Color GRID_MAJOR = new Color(0xded7e8);
    public static final Color WIRE_ON = PastelPalette.MINT_DARK;
    public static final Color WIRE_OFF = PastelPalette.LAVENDER_DARK;
    public static final Color ACCENT = PastelPalette.PEACH_DARK;
    public static final Color TEXT = PastelPalette.TEXT;
    public static final Color TEXT_DIM = PastelPalette.TEXT_DIM;
    public static final Color BORDER = PastelPalette.BORDER;
    public static final Color PORT = PastelPalette.CREAM;
    public static final Color PORT_RING = PastelPalette.LAVENDER_DARK;

    // ---- gate body colours
    private static final Color LOGIC_BODY = new Color(0xe8e1f1);
    private static final Color INPUT_BODY = new Color(0xdceee5);
    private static final Color INPUT_BORDER = new Color(0x86b69d);
    private static final Color OUTPUT_BODY = new Color(0xf3dedf);
    private static final Color OUTPUT_BORDER = new Color(0xc98f96);
    private static final Color LED_OFF = new Color(0x4b4f5c);
    private static final Color SHADOW = new Color(0, 0, 0, 90);
    private static final Font LABEL_FONT = new Font("SansSerif", Font.BOLD, 15);
    private static final Font ICON_FONT = new Font("SansSerif", Font.BOLD, 11);

    // ---- gate geometry (board pixels)
    /** Corner arc diameter of a gate body. */
    private static final int GATE_ARC = 14;
    /** Corner arc diameter of a palette icon. */
    private static final int ICON_ARC = 10;
    /** Drop-shadow offset below/right of the gate body. */
    private static final int SHADOW_DX = 3;
    private static final int SHADOW_DY = 4;
    /** Inversion bubble (NOT/NAND/NOR...) diameter and its inset from the right edge. */
    private static final int BUBBLE_SIZE = 10;
    private static final int BUBBLE_RIGHT_INSET = 16;
    /** Output-state LED diameter and its inset from the bottom-right corner. */
    private static final int LED_SIZE = 8;
    private static final int LED_INSET = 15;
    /** Port circle radius, normal and while hovered. */
    private static final int PORT_RADIUS = 4;
    private static final int PORT_RADIUS_HOVER = 6;

    // ---- stroke widths (screen pixels; divided by zoom when used on the board)
    private static final double OUTLINE_WIDTH = 1.4;
    private static final double SELECTED_OUTLINE_WIDTH = 2.6;
    private static final double DETAIL_WIDTH = 1.2;
    private static final double GHOST_OUTLINE_WIDTH = 1.8;
    private static final double GHOST_DASH = 6;
    private static final double GHOST_GAP = 5;

    private GatePainter() {
    }

    /**
     * Paints a placed gate: drop shadow, rounded body, outline (accent when selected),
     * centred type label, an inversion bubble for inverting gates and an output LED.
     */
    public static void paintGate(Graphics2D g2, Gate gate, boolean selected, double zoom) {
        GateType type = gate.type();
        int x = gate.x();
        int y = gate.y();
        int w = Gate.WIDTH;
        int h = Gate.HEIGHT;

        g2.setColor(SHADOW);
        g2.fillRoundRect(x + SHADOW_DX, y + SHADOW_DY, w, h, GATE_ARC, GATE_ARC);

        g2.setColor(bodyColor(type));
        g2.fillRoundRect(x, y, w, h, GATE_ARC, GATE_ARC);

        g2.setStroke(zoomedStroke(selected ? SELECTED_OUTLINE_WIDTH : OUTLINE_WIDTH, zoom));
        g2.setColor(selected ? ACCENT : borderColor(type));
        g2.drawRoundRect(x, y, w, h, GATE_ARC, GATE_ARC);

        drawCenteredLabel(g2, type.label(), LABEL_FONT, x, y, w, h);

        if (type.invertedOutput()) {
            // Classic "bubble" on the output side, vertically centred.
            int bubbleX = x + w - BUBBLE_RIGHT_INSET;
            int bubbleY = y + h / 2 - BUBBLE_SIZE / 2;
            g2.setColor(bodyColor(type));
            g2.fillOval(bubbleX, bubbleY, BUBBLE_SIZE, BUBBLE_SIZE);
            g2.setColor(borderColor(type));
            g2.setStroke(zoomedStroke(DETAIL_WIDTH, zoom));
            g2.drawOval(bubbleX, bubbleY, BUBBLE_SIZE, BUBBLE_SIZE);
        }

        g2.setColor(gate.output() ? WIRE_ON : LED_OFF);
        g2.fillOval(x + w - LED_INSET, y + h - LED_INSET, LED_SIZE, LED_SIZE);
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
        g2.setColor(PORT);
        g2.fillOval(center.x - r, center.y - r, r * 2, r * 2);
        g2.setColor(hovered ? ACCENT : PORT_RING);
        g2.drawOval(center.x - r, center.y - r, r * 2, r * 2);
    }

    /** Paints the dashed placement preview shown while dragging a gate in from the palette. */
    public static void paintGhost(Graphics2D g2, GateType type, int x, int y, double zoom) {
        g2.setColor(bodyColor(type));
        g2.fillRoundRect(x, y, Gate.WIDTH, Gate.HEIGHT, GATE_ARC, GATE_ARC);
        g2.setColor(ACCENT);
        g2.setStroke(new BasicStroke((float) (GHOST_OUTLINE_WIDTH / zoom), BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND, 10f,
                new float[]{(float) (GHOST_DASH / zoom), (float) (GHOST_GAP / zoom)}, 0f));
        g2.drawRoundRect(x, y, Gate.WIDTH, Gate.HEIGHT, GATE_ARC, GATE_ARC);
        drawCenteredLabel(g2, type.label(), LABEL_FONT, x, y, Gate.WIDTH, Gate.HEIGHT);
    }

    /** Paints a small, unzoomed gate icon in the given box (used by the palette). */
    public static void paintIcon(Graphics2D g2, GateType type, int x, int y, int w, int h) {
        g2.setColor(bodyColor(type));
        g2.fillRoundRect(x, y, w, h, ICON_ARC, ICON_ARC);
        g2.setColor(borderColor(type));
        g2.setStroke(new BasicStroke((float) DETAIL_WIDTH));
        g2.drawRoundRect(x, y, w, h, ICON_ARC, ICON_ARC);

        drawCenteredLabel(g2, type.label(), ICON_FONT, x, y, w, h);
    }

    /** Draws {@code label} centred horizontally and vertically in the box (x, y, w, h). */
    private static void drawCenteredLabel(Graphics2D g2, String label, Font font,
                                          int x, int y, int w, int h) {
        g2.setColor(TEXT);
        g2.setFont(font);
        FontMetrics fm = g2.getFontMetrics();
        int textX = x + (w - fm.stringWidth(label)) / 2;
        // Centre the line box, then move down to the baseline.
        int textY = y + (h - fm.getHeight()) / 2 + fm.getAscent();
        g2.drawString(label, textX, textY);
    }

    /** Solid stroke whose on-screen width stays {@code width} regardless of zoom. */
    private static BasicStroke zoomedStroke(double width, double zoom) {
        return new BasicStroke((float) (width / zoom));
    }

    private static Color bodyColor(GateType type) {
        return switch (type) {
            case INPUT -> INPUT_BODY;
            case OUTPUT -> OUTPUT_BODY;
            default -> LOGIC_BODY;
        };
    }

    private static Color borderColor(GateType type) {
        return switch (type) {
            case INPUT -> INPUT_BORDER;
            case OUTPUT -> OUTPUT_BORDER;
            default -> BORDER;
        };
    }
}
