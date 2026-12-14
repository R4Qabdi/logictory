package com.logictory.ui.freeplay;

import com.logictory.game.GateType;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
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
    private static final int TITLE_GAP = 10;
    private static final int ITEM_GAP = 6;

    /** Palette offering every gate type. */
    public GatePalette(CircuitCanvas canvas) {
        this(canvas, List.of(GateType.values()));
    }

    /** Palette offering only {@code types}, in the given order (used by levels). */
    public GatePalette(CircuitCanvas canvas, List<GateType> types) {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        ThemeManager.style(this, c -> c.setBackground(ThemeManager.palette().surfaceAlt()));
        setBorder(new EmptyBorder(16, 12, 16, 12));

        add(buildTitle());
        add(Box.createVerticalStrut(TITLE_GAP));

        for (GateType type : types) {
            add(new PaletteItem(type, canvas));
            add(Box.createVerticalStrut(ITEM_GAP));
        }
    }

    private static JLabel buildTitle() {
        JLabel title = new JLabel("GATES");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 11f));
        ThemeManager.style(title, t -> t.setForeground(ThemeManager.palette().lavenderStrong()));
        title.setAlignmentX(LEFT_ALIGNMENT);
        return title;
    }

    /** One draggable row: a gate icon followed by the gate's display name. */
    private static final class PaletteItem extends JComponent {
        private static final int ITEM_WIDTH = 148;
        private static final int ITEM_HEIGHT = 46;
        private static final int ITEM_ARC = 14;
        private static final int ICON_X = 8;
        private static final int ICON_WIDTH = 52;
        private static final int ICON_HEIGHT = 28;
        private static final int NAME_X = 70;
        /** Rough baseline adjustment so the name sits vertically centred. */
        private static final int NAME_BASELINE_OFFSET = 4;
        private static final Font NAME_FONT = new Font("SansSerif", Font.PLAIN, 12);
        private static final Font BADGE_FONT = new Font("SansSerif", Font.BOLD, 10);
        private static final int BADGE_RIGHT_MARGIN = 10;
        /** Opacity of an item whose gate limit is used up. */
        private static final float SPENT_ALPHA = 0.4f;

        private final GateType type;
        private final CircuitCanvas canvas;
        private boolean hovered;

        PaletteItem(GateType type, CircuitCanvas canvas) {
            this.type = type;
            this.canvas = canvas;
            setAlignmentX(LEFT_ALIGNMENT);
            setPreferredSize(new Dimension(ITEM_WIDTH, ITEM_HEIGHT));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, ITEM_HEIGHT));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            // Registers with the tooltip manager; the text itself comes from getToolTipText().
            setToolTipText("");
            setName("palette-" + type.name());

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

                @Override
                public void mouseEntered(MouseEvent e) {
                    setCursor(Cursor.getPredefinedCursor(locked() ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            };
            addMouseListener(dragForwarder);
            addMouseMotionListener(dragForwarder);
        }

        /** Whether the level forbids this gate: it stays visible but cannot be dragged. */
        private boolean locked() {
            return !canvas.allowsGate(type);
        }

        @Override
        public String getToolTipText(MouseEvent event) {
            return locked() ? type.displayName() + " is not allowed in this level"
                    : "Drag " + type.displayName() + " onto the board";
        }

        /** Mouse events arrive in item coordinates; the canvas wants its own. */
        private Point toCanvas(MouseEvent e) {
            return SwingUtilities.convertPoint(this, e.getPoint(), canvas);
        }

        /** A small padlock at the right edge, drawn with shapes so it does not depend on the font. */
        private void paintLock(Graphics2D g2, java.awt.Color color) {
            int bodyW = 12;
            int bodyH = 9;
            int x = getWidth() - BADGE_RIGHT_MARGIN - bodyW;
            int y = getHeight() / 2 - 2;
            g2.setColor(color);
            g2.fillRoundRect(x, y, bodyW, bodyH, 3, 3);
            g2.setStroke(new java.awt.BasicStroke(1.8f));
            g2.drawArc(x + 2, y - 7, bodyW - 4, 12, 0, 180);
            g2.drawLine(x + 2, y - 1, x + 2, y);
            g2.drawLine(x + bodyW - 2, y - 1, x + bodyW - 2, y);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            ThemePalette p = ThemeManager.palette();
            boolean locked = locked();
            int remaining = canvas.remainingGates(type);
            boolean limited = !locked && remaining != Integer.MAX_VALUE;
            if (locked || remaining == 0) {
                g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, SPENT_ALPHA));
            }
            boolean highlight = hovered && !locked;
            g2.setColor(highlight ? p.lavender() : p.surface());
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ITEM_ARC, ITEM_ARC);
            g2.setColor(highlight ? p.lavenderStrong() : p.border());
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ITEM_ARC, ITEM_ARC);

            GatePainter.paintIcon(g2, type, ICON_X, (getHeight() - ICON_HEIGHT) / 2, ICON_WIDTH, ICON_HEIGHT);

            g2.setColor(p.text());
            g2.setFont(NAME_FONT);
            g2.drawString(type.displayName(), NAME_X, getHeight() / 2 + NAME_BASELINE_OFFSET);

            if (locked) {
                paintLock(g2, p.textDim());
            } else if (limited) {
                // Level gate limit: show how many more of this gate may be placed.
                String badge = remaining + " left";
                g2.setFont(BADGE_FONT);
                g2.setColor(remaining == 0 ? p.error() : p.textDim());
                int badgeX = getWidth() - BADGE_RIGHT_MARGIN - g2.getFontMetrics().stringWidth(badge);
                g2.drawString(badge, badgeX, getHeight() / 2 + NAME_BASELINE_OFFSET);
            }

            g2.dispose();
        }
    }
}
