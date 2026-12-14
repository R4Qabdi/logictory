package com.logictory.ui;

import com.logictory.level.Level;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only goal truth table shown while playing a level and in level previews.
 *
 * <p>A caption row ("GOAL TABLE" / "n IN · m OUT · k ROWS") sits above a rounded grid
 * with one header row of input then output labels, followed by the level's goal rows in
 * display order. Rows are zebra-striped, expected 1s in output columns are drawn as mint
 * pills, and a failed row can be highlighted in rose. All colours follow the theme.</p>
 */
public final class LevelGoalTable extends JPanel {
    private static final float CAPTION_FONT_SIZE = 11f;
    private static final int ARC = 16;

    /** Tables with at least this many columns use a smaller font and tighter padding. */
    private static final int DENSE_COLUMN_THRESHOLD = 7;
    private static final int DENSE_PADDING_X = 5;
    private static final int NORMAL_PADDING_X = 10;
    private static final int DENSE_FONT_SIZE = 11;
    private static final int NORMAL_FONT_SIZE = 12;
    private static final int HEADER_PADDING_Y = 5;
    private static final int DATA_PADDING_Y = 3;

    private enum Kind { HEADER_IN, HEADER_OUT, INPUT, OUTPUT }

    /** Data cells (not headers) in row-major order, used for row highlighting. */
    private final List<Cell> rowCells = new ArrayList<>();
    private final int columnCount;
    private final int rowCount;
    /** Horizontal cell padding; depends on table density. */
    private final int paddingX;
    private int highlightedRow = -1;

    /** Builds the table for {@code level}'s inputs, outputs and goal rows. */
    public LevelGoalTable(Level level) {
        setLayout(new BorderLayout(0, 8));
        setName("goal-table");
        setOpaque(false);

        columnCount = level.inputCount() + level.outputCount();
        rowCount = level.rowCount();
        boolean dense = columnCount >= DENSE_COLUMN_THRESHOLD;
        paddingX = dense ? DENSE_PADDING_X : NORMAL_PADDING_X;
        int fontSize = dense ? DENSE_FONT_SIZE : NORMAL_FONT_SIZE;

        add(buildCaption(level), BorderLayout.NORTH);
        add(buildGrid(level, fontSize), BorderLayout.CENTER);
    }

    /** Highlights the row that failed a check, or clears highlighting with a negative value. */
    public void highlightRow(int row) {
        highlightedRow = row;
        repaint();
    }

    private static JPanel buildCaption(Level level) {
        JPanel caption = Ui.clear(new BorderLayout(8, 0));
        JLabel title = Ui.eyebrow("Goal table");
        title.setFont(title.getFont().deriveFont(Font.BOLD, CAPTION_FONT_SIZE));
        JLabel summary = Ui.dim(level.inputCount() + " IN  ·  " + level.outputCount() + " OUT  ·  "
                + level.rowCount() + (level.rowCount() == 1 ? " ROW" : " ROWS"), CAPTION_FONT_SIZE);
        summary.setFont(summary.getFont().deriveFont(Font.BOLD));
        caption.add(title, BorderLayout.WEST);
        caption.add(summary, BorderLayout.EAST);
        return caption;
    }

    /** Builds the header row plus one row per goal row. */
    private JPanel buildGrid(Level level, int fontSize) {
        JPanel grid = new JPanel(new GridLayout(rowCount + 1, columnCount, 0, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                ThemePalette p = ThemeManager.palette();
                g2.setColor(p.surface());
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
                g2.setColor(p.border());
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
                g2.dispose();
            }
        };
        grid.setName("goal-table-grid");
        grid.setOpaque(false);
        grid.setBorder(new EmptyBorder(4, 4, 4, 4));

        Font headerFont = new Font(Font.MONOSPACED, Font.BOLD, fontSize);
        Font cellFont = new Font(Font.MONOSPACED, Font.BOLD, fontSize);
        int inputCount = level.inputCount();

        for (int column = 0; column < columnCount; column++) {
            boolean output = column >= inputCount;
            String text = output
                    ? level.outputLabels().get(column - inputCount)
                    : level.inputLabels().get(column);
            grid.add(new Cell(text, output ? Kind.HEADER_OUT : Kind.HEADER_IN, -1, false, headerFont,
                    HEADER_PADDING_Y));
        }

        for (int row = 0; row < rowCount; row++) {
            for (int column = 0; column < columnCount; column++) {
                boolean output = column >= inputCount;
                boolean value = output
                        ? level.outputValue(row, column - inputCount)
                        : level.inputValue(row, column);
                Cell cell = new Cell(value ? "1" : "0", output ? Kind.OUTPUT : Kind.INPUT, row, value,
                        cellFont, DATA_PADDING_Y);
                // The first output column gets a divider on its left edge.
                cell.dividerLeft = column == inputCount;
                rowCells.add(cell);
                grid.add(cell);
            }
        }
        return grid;
    }

    /** One table cell; paints its own stripe, highlight and value pill from the current palette. */
    private final class Cell extends JLabel {
        private final Kind kind;
        private final int row;
        private final boolean on;
        private boolean dividerLeft;

        Cell(String text, Kind kind, int row, boolean on, Font font, int paddingY) {
            super(text, SwingConstants.CENTER);
            this.kind = kind;
            this.row = row;
            this.on = on;
            setFont(font);
            setOpaque(false);
            setBorder(new EmptyBorder(paddingY, paddingX, paddingY, paddingX));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            ThemePalette p = ThemeManager.palette();
            Color fill = null;
            if (kind == Kind.HEADER_IN || kind == Kind.HEADER_OUT) {
                fill = kind == Kind.HEADER_OUT ? p.mint() : p.lavender();
            } else if (row == highlightedRow) {
                fill = p.rose();
            } else if (row % 2 == 1) {
                fill = p.surfaceAlt();
            }
            if (fill != null) {
                g2.setColor(fill);
                g2.fillRect(0, 0, getWidth(), getHeight());
            }
            if (dividerLeft) {
                g2.setColor(p.border());
                g2.drawLine(0, 0, 0, getHeight());
            }
            Color text;
            switch (kind) {
                case HEADER_IN -> text = p.lavenderStrong();
                case HEADER_OUT -> text = p.mintStrong();
                case OUTPUT -> {
                    if (on) {
                        FontMetrics fm = g2.getFontMetrics(getFont());
                        int size = Math.min(getHeight() - 4, fm.getHeight() + 2);
                        int w = Math.max(size, fm.stringWidth("1") + 12);
                        g2.setColor(p.mintStrong());
                        g2.fillRoundRect((getWidth() - w) / 2, (getHeight() - size) / 2, w, size, size, size);
                        text = p.onAccent();
                    } else {
                        text = p.textDim();
                    }
                }
                default -> text = on ? p.text() : p.textDim();
            }
            setForeground(text);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
