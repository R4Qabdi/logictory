package com.logictory.ui.freeplay;

import com.logictory.game.GateType;
import com.logictory.ui.PastelPalette;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/**
 * Left-hand palette; dragging an item drops a new gate onto the board.
 *
 * <p>Items don't use Swing drag-and-drop. Instead each item forwards its own press/drag/release
 * events to the {@link CircuitCanvas} (converted into canvas coordinates), and the canvas
 * renders a ghost gate and places it on release.</p>
 */
public final class GatePalette extends JPanel {
    private static final Color PANEL_BG = PastelPalette.LAVENDER;
    private static final Color ITEM_BG = PastelPalette.CREAM;
    private static final int TITLE_GAP = 10;
    private static final int ITEM_GAP = 6;

    /** Palette offering every gate type. */
    public GatePalette(CircuitCanvas canvas) {
        this(canvas, List.of(GateType.values()));
    }

    /** Palette offering only {@code types}, in the given order (used by levels). */
    public GatePalette(CircuitCanvas canvas, List<GateType> types) {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(PANEL_BG);
        setBorder(new EmptyBorder(14, 12, 14, 12));

        add(buildTitle());
        add(Box.createVerticalStrut(TITLE_GAP));

        for (GateType type : types) {
            add(new PaletteItem(type, canvas));
            add(Box.createVerticalStrut(ITEM_GAP));
        }
    }

    private static JLabel buildTitle() {
        JLabel title = new JLabel("GATES");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 13f));
        title.setForeground(GatePainter.TEXT_DIM);
        title.setAlignmentX(LEFT_ALIGNMENT);
        return title;
    }

    /** One draggable row: a gate icon followed by the gate's display name. */
    private static final class PaletteItem extends JComponent {
        private static final int ITEM_WIDTH = 148;
        private static final int ITEM_HEIGHT = 46;
        private static final int ITEM_ARC = 10;
        private static final int ICON_X = 8;
        private static final int ICON_WIDTH = 46;
        private static final int ICON_HEIGHT = 28;
        private static final int NAME_X = 64;
        /** Rough baseline adjustment so the name sits vertically centred. */
        private static final int NAME_BASELINE_OFFSET = 4;
        private static final Font NAME_FONT = new Font("SansSerif", Font.PLAIN, 12);

        private final GateType type;
        private final CircuitCanvas canvas;

        PaletteItem(GateType type, CircuitCanvas canvas) {
            this.type = type;
            this.canvas = canvas;
            setAlignmentX(LEFT_ALIGNMENT);
            setPreferredSize(new Dimension(ITEM_WIDTH, ITEM_HEIGHT));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, ITEM_HEIGHT));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("Drag " + type.displayName() + " onto the board");

            MouseAdapter dragForwarder = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (!SwingUtilities.isLeftMouseButton(e)) {
                        return;
                    }
                    canvas.beginPaletteDrag(type, toCanvas(e));
                }

                // Drag/release are forwarded unconditionally; the canvas ignores them when no
                // palette drag is in progress.
                @Override
                public void mouseDragged(MouseEvent e) {
                    canvas.updatePaletteDrag(toCanvas(e));
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    canvas.endPaletteDrag(toCanvas(e));
                }
            };
            addMouseListener(dragForwarder);
            addMouseMotionListener(dragForwarder);
        }

        /** Mouse events arrive in item coordinates; the canvas wants its own. */
        private Point toCanvas(MouseEvent e) {
            return SwingUtilities.convertPoint(this, e.getPoint(), canvas);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            g2.setColor(ITEM_BG);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ITEM_ARC, ITEM_ARC);

            GatePainter.paintIcon(g2, type, ICON_X, (getHeight() - ICON_HEIGHT) / 2, ICON_WIDTH, ICON_HEIGHT);

            g2.setColor(GatePainter.TEXT);
            g2.setFont(NAME_FONT);
            g2.drawString(type.displayName(), NAME_X, getHeight() / 2 + NAME_BASELINE_OFFSET);

            g2.dispose();
        }
    }
}
