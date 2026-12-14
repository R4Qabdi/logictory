package com.logictory.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.logictory.prefs.AppPreferences;
import com.logictory.ui.freeplay.WireStyle;
import com.logictory.ui.kit.RoundedCard;
import com.logictory.ui.kit.Ui;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemeMode;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.logictory.ui.theme.ThemePalette.hex;

/**
 * Settings dialog: appearance (light/dark theme, interface scale) and board options.
 * Every change is applied and persisted immediately, so closing never loses an edit.
 */
public final class PreferencesDialog extends JDialog {
    /** A selectable UI scale and the label shown for it in the combo box. */
    private record ScaleOption(int percent, String label) {
        @Override
        public String toString() {
            return label;
        }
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
    private final Map<ThemeMode, JToggleButton> themeButtons = new EnumMap<>(ThemeMode.class);
    private final JComboBox<WireStyle> wireStyle = new JComboBox<>(WireStyle.values());
    private final JCheckBox showGrid = new JCheckBox("Show grid");
    private final JCheckBox snapToGrid = new JCheckBox("Snap gates to grid");
    private final JComboBox<ScaleOption> uiScale = new JComboBox<>(SCALE_OPTIONS.toArray(ScaleOption[]::new));
    /** Set while controls are changed programmatically, to suppress per-control change events. */
    private boolean updating;

    /**
     * Creates the (application-modal) dialog showing {@code current}.
     *
     * @param onChange receives a complete new {@link AppPreferences} after every edit
     */
    public PreferencesDialog(Window owner, AppPreferences current, Consumer<AppPreferences> onChange) {
        super(owner, "Settings", ModalityType.APPLICATION_MODAL);
        this.onChange = onChange;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);

        for (ThemeMode mode : ThemeMode.values()) {
            JToggleButton button = new JToggleButton((mode == ThemeMode.LIGHT ? "☀  " : "☾  ") + mode.displayName());
            button.setName("theme-" + mode.name().toLowerCase());
            button.setFocusable(false);
            themeButtons.put(mode, button);
        }

        // Populate the controls before wiring listeners so the initial values
        // don't fire spurious change notifications.
        showValues(current);
        themeButtons.values().forEach(b -> b.addActionListener(e -> notifyChange()));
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
        JPanel root = Ui.background(new JPanel(new BorderLayout(0, 14)), ThemePalette::background);
        root.setBorder(BorderFactory.createEmptyBorder(20, 20, 16, 20));

        JPanel header = Ui.clear(new BorderLayout(0, 2));
        header.add(Ui.eyebrow("Preferences"), BorderLayout.NORTH);
        header.add(Ui.title("Settings", 20f), BorderLayout.CENTER);

        JPanel sections = Ui.clear(new GridLayout(0, 1, 0, 12));
        sections.add(section("Appearance", buildAppearance()));
        sections.add(section("Board", buildBoard()));

        root.add(header, BorderLayout.NORTH);
        root.add(sections, BorderLayout.CENTER);
        root.add(buildButtons(), BorderLayout.SOUTH);
        return root;
    }

    private static JComponent section(String title, JComponent body) {
        RoundedCard card = new RoundedCard(new BorderLayout(0, 10));
        card.padding(14, 16, 14, 16);
        JLabel heading = Ui.text(title, 14f, Font.BOLD);
        card.add(heading, BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildAppearance() {
        JPanel form = Ui.clear(new GridBagLayout());
        GridBagConstraints gbc = formConstraints();

        // Segmented Light / Dark toggle.
        JPanel segment = Ui.clear(new GridLayout(1, 2, 0, 0));
        ButtonGroup group = new ButtonGroup();
        for (ThemeMode mode : ThemeMode.values()) {
            JToggleButton button = themeButtons.get(mode);
            String side = mode == ThemeMode.LIGHT ? "left" : "right";
            ThemeManager.style(button, b -> {
                ThemePalette p = ThemeManager.palette();
                b.putClientProperty(FlatClientProperties.STYLE,
                        "arc: 999; focusWidth: 0; margin: 6,18,6,18;"
                                + " background: " + hex(p.surfaceAlt()) + ";"
                                + " selectedBackground: " + hex(p.lavenderStrong()) + ";"
                                + " selectedForeground: " + hex(p.onAccent()) + ";"
                                + " borderColor: " + hex(p.border()));
                b.putClientProperty("JButton.segmentPosition", side);
            });
            group.add(button);
            segment.add(button);
        }
        addRow(form, gbc, 0, "Theme", segment);
        addRow(form, gbc, 1, "Interface scale", uiScale);
        return form;
    }

    private JPanel buildBoard() {
        JPanel form = Ui.clear(new GridBagLayout());
        GridBagConstraints gbc = formConstraints();
        addRow(form, gbc, 0, "Wire style", wireStyle);
        showGrid.setOpaque(false);
        snapToGrid.setOpaque(false);
        JPanel checks = Ui.clear(new FlowLayout(FlowLayout.LEFT, 0, 0));
        checks.add(showGrid);
        checks.add(javax.swing.Box.createHorizontalStrut(18));
        checks.add(snapToGrid);
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.gridwidth = 2;
        form.add(checks, gbc);
        return form;
    }

    private static GridBagConstraints formConstraints() {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 0, 5, 12);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        return gbc;
    }

    private static void addRow(JPanel form, GridBagConstraints gbc, int row, String label, JComponent control) {
        gbc.gridwidth = 1;
        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0;
        form.add(Ui.dim(label, 13f), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        form.add(control, gbc);
    }

    /** "Reset to Defaults" on the left, "Done" (the default button) on the right. */
    private JPanel buildButtons() {
        JButton reset = Ui.secondary("Reset to Defaults");
        reset.addActionListener(e -> resetDefaults());
        JButton close = Ui.primary("Done");
        close.addActionListener(e -> dispose());

        JPanel buttons = Ui.clear(new BorderLayout());
        JLabel note = Ui.dim("Changes save automatically.", 11f);
        JPanel left = Ui.clear(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.add(reset);
        left.add(note);
        buttons.add(left, BorderLayout.WEST);
        buttons.add(close, BorderLayout.EAST);

        getRootPane().setDefaultButton(close);
        return buttons;
    }

    /** Sets every control to the given preferences without notifying listeners of the field changes. */
    private void showValues(AppPreferences values) {
        themeButtons.get(values.theme()).setSelected(true);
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
        ThemeMode theme = themeButtons.get(ThemeMode.DARK).isSelected() ? ThemeMode.DARK : ThemeMode.LIGHT;
        onChange.accept(new AppPreferences(
                (WireStyle) wireStyle.getSelectedItem(),
                showGrid.isSelected(),
                snapToGrid.isSelected(),
                scalePercent(uiScale.getSelectedIndex()),
                theme));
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
