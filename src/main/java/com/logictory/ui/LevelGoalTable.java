package com.logictory.ui;

import com.logictory.level.Level;
import com.logictory.ui.freeplay.GatePainter;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only goal truth table shown while playing a campaign level (and in the
 * level browser preview).
 *
 * <p>Layout: a caption row ("GOAL TRUTH TABLE" / "n IN / m OUT") above a grid
 * with one header row of input then output labels, followed by one row per
 * input combination. Row {@code r} corresponds to input mask {@code r}, as
 * defined by {@link Level#inputValue(int, int)}.
 */
public final class LevelGoalTable extends JPanel {
    private static final Color TABLE_BG = PastelPalette.CREAM;
    private static final Color TABLE_LINE = PastelPalette.BORDER;
    private static final Color HEADER_BG = PastelPalette.LAVENDER;
    private static final Color MISMATCH_BG = PastelPalette.ROSE;
    private static final Color GREEN = PastelPalette.MINT_DARK;
    private static final Color CAPTION_TITLE_COLOR = new Color(0x6f6680);
    private static final Color CAPTION_SUMMARY_COLOR = new Color(0x9a7cb0);
    private static final float CAPTION_FONT_SIZE = 11f;

    /** Tables with at least this many columns use a smaller font and tighter padding. */
    private static final int DENSE_COLUMN_THRESHOLD = 6;
    private static final int DENSE_PADDING_X = 5;
    private static final int NORMAL_PADDING_X = 9;
    private static final int DENSE_FONT_SIZE = 10;
    private static final int NORMAL_FONT_SIZE = 11;
    private static final int HEADER_PADDING_Y = 3;
    private static final int DATA_PADDING_Y = 2;

    /** Data cells (not headers) in row-major order, used for row highlighting. */
    private final List<JLabel> rowCells = new ArrayList<>();
    private final int columnCount;
    private final int rowCount;
    /** Horizontal cell padding; depends on table density. */
    private final int paddingX;

    /** Builds the table for {@code level}'s inputs, outputs and expected values. */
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
    public void highlightRow(int mask) {
        for (int index = 0; index < rowCells.size(); index++) {
            JLabel cell = rowCells.get(index);
            int row = index / columnCount;
            // Only opaque labels paint their background, so opacity toggles the highlight.
            cell.setOpaque(mask >= 0 && row == mask);
            cell.setBackground(MISMATCH_BG);
        }
        repaint();
    }

    private static JPanel buildCaption(Level level) {
        JPanel caption = new JPanel(new BorderLayout(8, 0));
        caption.setOpaque(false);
        JLabel title = captionLabel("GOAL TRUTH TABLE", CAPTION_TITLE_COLOR, SwingConstants.LEADING);
        JLabel summary = captionLabel(level.inputCount() + " IN  /  " + level.outputCount() + " OUT",
                CAPTION_SUMMARY_COLOR, SwingConstants.RIGHT);
        caption.add(title, BorderLayout.WEST);
        caption.add(summary, BorderLayout.EAST);
        return caption;
    }

    private static JLabel captionLabel(String text, Color color, int alignment) {
        JLabel label = new JLabel(text, alignment);
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(Font.BOLD, CAPTION_FONT_SIZE));
        return label;
    }

    /** Builds the header row plus one row per input mask; output columns are tinted green. */
    private JPanel buildGrid(Level level, int fontSize) {
        JPanel grid = new JPanel(new GridLayout(rowCount + 1, columnCount, 0, 0));
        grid.setName("goal-table-grid");
        grid.setOpaque(true);
        grid.setBackground(TABLE_BG);
        grid.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(TABLE_LINE),
                new EmptyBorder(4, 4, 4, 4)));

        Font headerFont = new Font(Font.MONOSPACED, Font.BOLD, fontSize);
        Font cellFont = new Font(Font.MONOSPACED, Font.PLAIN, fontSize);
        int inputCount = level.inputCount();

        for (int column = 0; column < columnCount; column++) {
            boolean output = column >= inputCount;
            String text = output
                    ? level.outputLabels().get(column - inputCount)
                    : level.inputLabels().get(column);
            grid.add(headerCell(text, output ? GREEN : GatePainter.TEXT_DIM, headerFont));
        }

        for (int mask = 0; mask < rowCount; mask++) {
            for (int column = 0; column < columnCount; column++) {
                boolean output = column >= inputCount;
                boolean value = output
                        ? level.outputValue(mask, column - inputCount)
                        : level.inputValue(mask, column);
                JLabel cell = dataCell(value ? "1" : "0", output ? GREEN : GatePainter.TEXT, cellFont);
                rowCells.add(cell);
                grid.add(cell);
            }
        }
        return grid;
    }

    /** Opaque header cell on the header background. */
    private JLabel headerCell(String text, Color color, Font font) {
        JLabel label = baseCell(text, color, font, HEADER_PADDING_Y);
        label.setOpaque(true);
        label.setBackground(HEADER_BG);
        return label;
    }

    /** Transparent data cell; becomes opaque only while its row is highlighted. */
    private JLabel dataCell(String text, Color color, Font font) {
        JLabel label = baseCell(text, color, font, DATA_PADDING_Y);
        label.setOpaque(false);
        return label;
    }

    private JLabel baseCell(String text, Color color, Font font, int paddingY) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(font);
        label.setForeground(color);
        label.setBorder(new EmptyBorder(paddingY, paddingX, paddingY, paddingX));
        return label;
    }
}
