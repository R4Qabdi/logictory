package com.logictory.ui;

import com.logictory.prefs.AppPreferences;
import com.logictory.ui.freeplay.GatePainter;
import com.logictory.ui.freeplay.WireStyle;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.List;
import java.util.function.Consumer;

/**
 * Preferences dialog. Every change is applied and persisted immediately, so
 * closing the dialog never loses an edit.
 */
public final class PreferencesDialog extends JDialog {
    /** A selectable UI scale and the label shown for it in the combo box. */
    private record ScaleOption(int percent, String label) {
    }

    /** Available UI scales, in combo-box order. */
    private static final List<ScaleOption> SCALE_OPTIONS = List.of(
            new ScaleOption(75, "75% — Compact"),
            new ScaleOption(100, "100% — Default"),
            new ScaleOption(125, "125% — Large"),
            new ScaleOption(150, "150% — Larger"),
            new ScaleOption(200, "200% — Maximum"));
    /** Index of the 100% option; used when a stored scale doesn't match any option. */
    private static final int DEFAULT_SCALE_INDEX = 1;

    private final Consumer<AppPreferences> onChange;
    private final JComboBox<WireStyle> wireStyle = new JComboBox<>(WireStyle.values());
    private final JCheckBox showGrid = new JCheckBox("Show grid");
    private final JCheckBox snapToGrid = new JCheckBox("Snap gates to grid");
    private final JComboBox<String> uiScale = new JComboBox<>(
            SCALE_OPTIONS.stream().map(ScaleOption::label).toArray(String[]::new));
    /** Set while controls are changed programmatically, to suppress per-control change events. */
    private boolean updating;

    /**
     * Creates the (application-modal) dialog showing {@code current}.
     *
     * @param onChange receives a complete new {@link AppPreferences} after every edit
     */
    public PreferencesDialog(Window owner, AppPreferences current, Consumer<AppPreferences> onChange) {
        super(owner, "Preferences", ModalityType.APPLICATION_MODAL);
        this.onChange = onChange;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);

        // Populate the controls before wiring listeners so the initial values
        // don't fire spurious change notifications.
        showValues(current);
        wireStyle.addActionListener(e -> notifyChange());
        showGrid.addActionListener(e -> notifyChange());
        snapToGrid.addActionListener(e -> notifyChange());
        uiScale.addActionListener(e -> notifyChange());

        setContentPane(buildContent());
        // Pack once to establish baseline sizes, scale, then pack to fit the scaled result.
        pack();
        UiScale.apply(this, current.uiScalePercent());
        pack();
        setLocationRelativeTo(owner);
    }

    private JPanel buildContent() {
        JPanel root = new JPanel(new BorderLayout(12, 14));
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));

        JLabel title = new JLabel("Board Preferences");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 17f));
        root.add(title, BorderLayout.NORTH);
        root.add(buildForm(), BorderLayout.CENTER);
        root.add(buildButtons(), BorderLayout.SOUTH);
        return root;
    }

    /** Two-column form of labeled controls. */
    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 4, 6, 8);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0;
        gbc.gridy = 0;
        form.add(new JLabel("Wire style:"), gbc);
        gbc.gridx = 1;
        form.add(wireStyle, gbc);

        // Checkboxes span both columns.
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.gridwidth = 2;
        form.add(showGrid, gbc);

        gbc.gridy = 2;
        form.add(snapToGrid, gbc);

        // NOTE: gridwidth is still 2 for the rows below, so the "UI scale:" label
        // spans columns 0-1 while the combo (and the note under it) start in
        // column 1 and also span two cells. This is the existing layout and is
        // kept unchanged to preserve the dialog's appearance.
        gbc.gridy = 3;
        form.add(new JLabel("UI scale:"), gbc);
        gbc.gridx = 1;
        form.add(uiScale, gbc);

        gbc.gridy = 4;
        JLabel note = new JLabel("Changes are saved automatically.");
        note.setForeground(GatePainter.TEXT_DIM);
        note.setFont(note.getFont().deriveFont(Font.PLAIN, 11f));
        form.add(note, gbc);
        return form;
    }

    /** "Reset to Defaults" on the left, "Close" (the default button) on the right. */
    private JPanel buildButtons() {
        JButton reset = new JButton("Reset to Defaults");
        reset.addActionListener(e -> resetDefaults());
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        right.add(close);
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.add(reset, BorderLayout.WEST);
        buttons.add(right, BorderLayout.EAST);

        getRootPane().setDefaultButton(close);
        return buttons;
    }

    /** Sets every control to the given preferences without notifying listeners of the field changes. */
    private void showValues(AppPreferences values) {
        wireStyle.setSelectedItem(values.wireStyle());
        showGrid.setSelected(values.showGrid());
        snapToGrid.setSelected(values.snapToGrid());
        uiScale.setSelectedIndex(scaleIndex(values.uiScalePercent()));
    }

    /** Restores defaults in the controls and reports them as a single change. */
    private void resetDefaults() {
        updating = true;
        showValues(AppPreferences.defaults());
        updating = false;
        notifyChange();
    }

    /** Builds preferences from the current control values and forwards them to {@link #onChange}. */
    private void notifyChange() {
        if (updating) {
            return;
        }
        onChange.accept(new AppPreferences(
                (WireStyle) wireStyle.getSelectedItem(),
                showGrid.isSelected(),
                snapToGrid.isSelected(),
                scalePercent(uiScale.getSelectedIndex())));
    }

    /** Maps a scale percentage to its combo-box index, falling back to 100%. */
    private static int scaleIndex(int percent) {
        for (int index = 0; index < SCALE_OPTIONS.size(); index++) {
            if (SCALE_OPTIONS.get(index).percent() == percent) {
                return index;
            }
        }
        return DEFAULT_SCALE_INDEX;
    }

    /** Maps a combo-box index to its scale percentage, falling back to 100% (e.g. for no selection). */
    private static int scalePercent(int index) {
        return index >= 0 && index < SCALE_OPTIONS.size()
                ? SCALE_OPTIONS.get(index).percent()
                : SCALE_OPTIONS.get(DEFAULT_SCALE_INDEX).percent();
    }
}
