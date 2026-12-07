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

/** Read-only goal truth table shown while playing a campaign level. */
public final class LevelGoalTable extends JPanel {
    private static final Color TABLE_BG = PastelPalette.CREAM;
    private static final Color TABLE_LINE = PastelPalette.BORDER;
    private static final Color HEADER_BG = PastelPalette.LAVENDER;
    private static final Color MISMATCH_BG = PastelPalette.ROSE;
    private static final Color GREEN = PastelPalette.MINT_DARK;

    private final List<JLabel> rowCells = new ArrayList<>();
    private final int columnCount;
    private final int rowCount;
    private final int paddingX;

    public LevelGoalTable(Level level) {
        setLayout(new BorderLayout(0, 8));
        setName("goal-table");
        setOpaque(false);

        JPanel caption = new JPanel(new BorderLayout(8, 0));
        caption.setOpaque(false);
        JLabel title = new JLabel("GOAL TRUTH TABLE");
        title.setForeground(new Color(0x6f6680));
        title.setFont(title.getFont().deriveFont(Font.BOLD, 11f));
        JLabel summary = new JLabel(level.inputCount() + " IN  /  " + level.outputCount() + " OUT",
                SwingConstants.RIGHT);
        summary.setForeground(new Color(0x9a7cb0));
        summary.setFont(summary.getFont().deriveFont(Font.BOLD, 11f));
        caption.add(title, BorderLayout.WEST);
        caption.add(summary, BorderLayout.EAST);

        columnCount = level.inputCount() + level.outputCount();
        rowCount = level.rowCount();
        boolean dense = columnCount >= 6;
        paddingX = dense ? 5 : 9;

        JPanel grid = new JPanel(new GridLayout(rowCount + 1, columnCount, 0, 0));
        grid.setName("goal-table-grid");
        grid.setOpaque(true);
        grid.setBackground(TABLE_BG);
        grid.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(TABLE_LINE),
                new EmptyBorder(4, 4, 4, 4)));

        int fontSize = dense ? 10 : 11;
        Font headerFont = new Font(Font.MONOSPACED, Font.BOLD, fontSize);
        Font cellFont = new Font(Font.MONOSPACED, Font.PLAIN, fontSize);

        for (int column = 0; column < columnCount; column++) {
            boolean output = column >= level.inputCount();
            String text = output
                    ? level.outputLabels().get(column - level.inputCount())
                    : level.inputLabels().get(column);
            grid.add(cell(text, output ? GREEN : GatePainter.TEXT_DIM, headerFont, true, false));
        }

        for (int mask = 0; mask < rowCount; mask++) {
            for (int column = 0; column < columnCount; column++) {
                boolean output = column >= level.inputCount();
                String text = output
                        ? (level.outputValue(mask, column - level.inputCount()) ? "1" : "0")
                        : (level.inputValue(mask, column) ? "1" : "0");
                JLabel cell = cell(text, output ? GREEN : GatePainter.TEXT, cellFont, false, true);
                rowCells.add(cell);
                grid.add(cell);
            }
        }

        add(caption, BorderLayout.NORTH);
        add(grid, BorderLayout.CENTER);
    }

    /** Highlights the row that failed a check, or clears highlighting with a negative value. */
    public void highlightRow(int mask) {
        for (int index = 0; index < rowCells.size(); index++) {
            JLabel cell = rowCells.get(index);
            int row = index / columnCount;
            cell.setOpaque(mask >= 0 && row == mask);
            cell.setBackground(MISMATCH_BG);
        }
        repaint();
    }

    private JLabel cell(String text, Color color, Font font, boolean header, boolean data) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(font);
        label.setForeground(color);
        label.setOpaque(header);
        if (header) {
            label.setBackground(HEADER_BG);
        }
        if (data) {
            label.setBorder(new EmptyBorder(2, paddingX, 2, paddingX));
        } else {
            label.setBorder(new EmptyBorder(3, paddingX, 3, paddingX));
        }
        return label;
    }
}
