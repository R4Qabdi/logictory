package com.logictory.ui.theme;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.JComponent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Owns the current {@link ThemeMode}. Switching installs the matching FlatLaf look and
 * feel tinted with the pastel palette, then re-runs every per-component styler.
 *
 * <p>Custom-painted components read {@link #palette()} while painting, so they follow
 * the theme automatically. Components whose colours are set once (labels, panels) register
 * a styler with {@link #style(JComponent, Consumer)}; stylers are stored on the component
 * itself, so no listener bookkeeping or leaks are involved, and dialogs opened later
 * pick up the right colours as they are built.</p>
 *
 * <p>All methods must be called on the Event Dispatch Thread (or before the UI exists).</p>
 */
public final class ThemeManager {
    private static final String STYLER_KEY = "logictory.themeStyler";

    private static ThemeMode mode = ThemeMode.LIGHT;
    private static final List<Runnable> LISTENERS = new ArrayList<>();

    private ThemeManager() {
    }

    public static ThemeMode mode() {
        return mode;
    }

    /** The palette of the current mode. */
    public static ThemePalette palette() {
        return paletteFor(mode);
    }

    public static ThemePalette paletteFor(ThemeMode mode) {
        return mode == ThemeMode.DARK ? ThemePalette.DARK : ThemePalette.LIGHT;
    }

    /**
     * Switches to {@code next}: installs the look and feel, refreshes every open window,
     * re-runs stylers and notifies listeners. Re-applying the current mode is cheap
     * enough to be harmless.
     */
    public static void apply(ThemeMode next) {
        mode = next == null ? ThemeMode.LIGHT : next;
        installLookAndFeel();
        if (!java.awt.GraphicsEnvironment.isHeadless()) {
            FlatLaf.updateUI();
        }
        for (Window window : Window.getWindows()) {
            restyle(window);
            window.repaint();
        }
        List.copyOf(LISTENERS).forEach(Runnable::run);
    }

    /** Registers a callback run after every theme switch (for state that is not a component). */
    public static void addListener(Runnable listener) {
        LISTENERS.add(listener);
    }

    /**
     * Runs {@code styler} on {@code component} now and again after every theme switch.
     * Replaces any styler registered earlier on the same component.
     *
     * @return the component, for chaining
     */
    public static <T extends JComponent> T style(T component, Consumer<? super T> styler) {
        component.putClientProperty(STYLER_KEY, styler);
        styler.accept(component);
        return component;
    }

    /** Re-runs the stylers of {@code root} and all its descendants. */
    @SuppressWarnings("unchecked")
    public static void restyle(Component root) {
        if (root instanceof JComponent component
                && component.getClientProperty(STYLER_KEY) instanceof Consumer<?> styler) {
            ((Consumer<JComponent>) styler).accept(component);
        }
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) {
                restyle(child);
            }
        }
        if (root instanceof javax.swing.JMenu menu) {
            restyle(menu.getPopupMenu());
        }
    }

    /** Sets FlatLaf variables and component defaults from the palette, then installs the base theme. */
    private static void installLookAndFeel() {
        ThemePalette p = palette();
        Map<String, String> extras = new LinkedHashMap<>();
        extras.put("@accentColor", ThemePalette.hex(p.accent()));
        extras.put("@background", ThemePalette.hex(p.background()));
        extras.put("@foreground", ThemePalette.hex(p.text()));
        extras.put("@componentBackground", ThemePalette.hex(p.surface()));
        extras.put("@buttonBackground", ThemePalette.hex(p.surface()));
        extras.put("@menuBackground", ThemePalette.hex(p.surface()));
        extras.put("@selectionBackground", ThemePalette.hex(p.lavenderStrong()));
        extras.put("@selectionForeground", ThemePalette.hex(p.onAccent()));
        extras.put("@selectionInactiveBackground", ThemePalette.hex(p.lavender()));
        extras.put("@selectionInactiveForeground", ThemePalette.hex(p.text()));
        extras.put("Component.borderColor", ThemePalette.hex(p.border()));
        extras.put("Component.disabledBorderColor", ThemePalette.hex(p.border()));
        extras.put("Component.focusWidth", "1");
        extras.put("Component.innerFocusWidth", "0");
        extras.put("Component.arc", "12");
        extras.put("Button.arc", "14");
        extras.put("TextComponent.arc", "10");
        extras.put("CheckBox.arc", "6");
        extras.put("ProgressBar.arc", "999");
        extras.put("Button.borderColor", ThemePalette.hex(p.border()));
        extras.put("Button.hoverBorderColor", ThemePalette.hex(p.lavenderStrong()));
        extras.put("Button.margin", "6,14,6,14");
        extras.put("ScrollBar.thumbArc", "999");
        extras.put("ScrollBar.thumbInsets", "2,2,2,2");
        extras.put("ScrollBar.width", "10");
        extras.put("ScrollBar.track", ThemePalette.hex(p.background()));
        extras.put("TabbedPane.selectedBackground", ThemePalette.hex(p.surface()));
        extras.put("TabbedPane.underlineColor", ThemePalette.hex(p.lavenderStrong()));
        extras.put("TabbedPane.tabSelectionHeight", "3");
        extras.put("TabbedPane.tabArc", "12");
        extras.put("TabbedPane.tabHeight", "34");
        extras.put("TabbedPane.showTabSeparators", "false");
        extras.put("Separator.foreground", ThemePalette.hex(p.border()));
        extras.put("PopupMenu.borderCornerRadius", "10");
        extras.put("ToolTip.background", ThemePalette.hex(p.surfaceAlt()));
        extras.put("ToolTip.foreground", ThemePalette.hex(p.text()));
        extras.put("TitlePane.unifiedBackground", "true");
        FlatLaf.setGlobalExtraDefaults(extras);
        if (mode == ThemeMode.DARK) {
            FlatDarkLaf.setup();
        } else {
            FlatLightLaf.setup();
        }
    }
}
