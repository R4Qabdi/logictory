package com.logictory.ui;

import com.logictory.level.LevelDraft;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.util.Set;

/**
 * Editable goal table for the level editor. Each row has one toggle pill per input and
 * per output, plus move-up / move-down / delete controls. The number of rows is free:
 * it does not have to be 2^inputs. Rows that repeat an earlier input combination are
 * tinted rose.
 *
 * <p>The table edits a {@link LevelDraft} directly and calls {@code onChange} after
 * every edit. Call {@link #rebuild()} after the draft's shape changes elsewhere.</p>
 */
public final class EditableGoalTable extends JPanel {
    private static final int PILL = 26;

    private final LevelDraft draft;
    private final Runnable onChange;

    public EditableGoalTable(LevelDraft draft, Runnable onChange) {
        super(new GridBagLayout());
        this.draft = draft;
        this.onChange = onChange;
        setName("editor-goal-table");
        setOpaque(false);
        rebuild();
    }

    /** Recreates every row from the draft. */
    public void rebuild() {
        removeAll();
        Set<Integer> duplicates = draft.duplicateRows();
        int inputs = draft.inputCount();
        int outputs = draft.outputCount();

        // Header.
        int col = 0;
        add(headerLabel("#", ThemePalette::textDim), cell(col++, 0));
        for (String label : draft.inputLabels()) {
            add(headerLabel(label, ThemePalette::lavenderStrong), cell(col++, 0));
        }
        add(headerLabel("→", ThemePalette::textDim), cell(col++, 0));
        for (String label : draft.outputLabels()) {
            add(headerLabel(label, ThemePalette::mintStrong), cell(col++, 0));
        }

        for (int row = 0; row < draft.rowCount(); row++) {
            int gridY = row + 1;
            boolean duplicate = duplicates.contains(row);
            col = 0;
            JLabel number = headerLabel(String.valueOf(row + 1),
                    duplicate ? ThemePalette::roseStrong : ThemePalette::textDim);
            number.setToolTipText(duplicate ? "This input combination is already used above." : null);
            add(number, cell(col++, gridY));
            for (int input = 0; input < inputs; input++) {
                int r = row;
                int i = input;
                add(new Pill(draft.input(row, input), Ui.Hue.LAVENDER, duplicate,
                        on -> draft.setInput(r, i, on), true), cell(col++, gridY));
            }
            add(headerLabel("→", ThemePalette::textDim), cell(col++, gridY));
            for (int output = 0; output < outputs; output++) {
                int r = row;
                int o = output;
                add(new Pill(draft.output(row, output), Ui.Hue.MINT, duplicate,
                        on -> draft.setOutput(r, o, on), false), cell(col++, gridY));
            }
            add(rowButton("↑", "Move row up", row > 0, () -> draft.moveRow(row(gridY), -1)), cell(col++, gridY));
            add(rowButton("↓", "Move row down", row < draft.rowCount() - 1,
                    () -> draft.moveRow(row(gridY), 1)), cell(col++, gridY));
            add(rowButton("✕", "Delete row", true, () -> draft.removeRow(row(gridY))), cell(col++, gridY));
        }

        // Filler that soaks up the extra space so rows stay packed at the top-left.
        GridBagConstraints filler = new GridBagConstraints();
        filler.gridx = col + 1;
        filler.gridy = draft.rowCount() + 1;
        filler.weightx = 1;
        filler.weighty = 1;
        add(Ui.clear(null), filler);

        revalidate();
        repaint();
    }

    private static int row(int gridY) {
        return gridY - 1;
    }

    private static GridBagConstraints cell(int x, int y) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x;
        c.gridy = y;
        c.insets = new Insets(2, 3, 2, 3);
        return c;
    }

    private static JLabel headerLabel(String text, java.util.function.Function<ThemePalette, Color> color) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        label.setPreferredSize(new Dimension(Math.max(PILL, label.getPreferredSize().width), PILL));
        Ui.foreground(label, color);
        return label;
    }

    /** A structural row action; rebuilds the table afterwards. */
    private JButton rowButton(String text, String tooltip, boolean enabled, Runnable action) {
        JButton button = Ui.ghost(text);
        button.setToolTipText(tooltip);
        button.setEnabled(enabled);
        button.setFocusable(false);
        button.setMargin(new Insets(1, 6, 1, 6));
        button.addActionListener(e -> {
            action.run();
            rebuild();
            onChange.run();
        });
        return button;
    }

    /** A round 0/1 toggle. Input edits can create or resolve duplicates, so they rebuild the table. */
    private final class Pill extends JToggleButton {
        private final Ui.Hue hue;
        private final boolean duplicate;

        Pill(boolean on, Ui.Hue hue, boolean duplicate, java.util.function.Consumer<Boolean> setter,
             boolean structural) {
            super(on ? "1" : "0", on);
            this.hue = hue;
            this.duplicate = duplicate;
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setBorder(new EmptyBorder(0, 0, 0, 0));
            setPreferredSize(new Dimension(PILL, PILL));
            setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
            addActionListener(e -> {
                setter.accept(isSelected());
                setText(isSelected() ? "1" : "0");
                if (structural) {
                    rebuild();
                }
                onChange.run();
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            ThemePalette p = ThemeManager.palette();
            boolean on = isSelected();
            boolean hover = getModel().isRollover();
            Color fill = on ? hue.strong() : (duplicate ? p.rose() : hover ? hue.soft() : p.surfaceAlt());
            g2.setColor(fill);
            g2.fillOval(1, 1, getWidth() - 3, getHeight() - 3);
            g2.setColor(on ? hue.strong() : duplicate ? p.roseStrong() : p.border());
            g2.drawOval(1, 1, getWidth() - 3, getHeight() - 3);
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            String text = on ? "1" : "0";
            g2.setColor(on ? p.onAccent() : p.textDim());
            g2.drawString(text, (getWidth() - fm.stringWidth(text)) / 2,
                    (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }
}
