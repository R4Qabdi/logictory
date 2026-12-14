package com.logictory.ui.kit;

import com.formdev.flatlaf.FlatClientProperties;
import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.border.EmptyBorder;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.function.Function;

import static com.logictory.ui.theme.ThemePalette.hex;
import static com.logictory.ui.theme.ThemePalette.mix;

/**
 * Small factory for consistently styled, theme-aware widgets: pill buttons, headings,
 * eyebrow labels and status chips. Every widget re-styles itself on theme switches.
 */
public final class Ui {
    /** Picks a hue (fill + strong) from the palette. */
    public enum Hue {
        LAVENDER(ThemePalette::lavender, ThemePalette::lavenderStrong),
        MINT(ThemePalette::mint, ThemePalette::mintStrong),
        PEACH(ThemePalette::peach, ThemePalette::peachStrong),
        ROSE(ThemePalette::rose, ThemePalette::roseStrong),
        SKY(ThemePalette::sky, ThemePalette::skyStrong);

        private final Function<ThemePalette, Color> soft;
        private final Function<ThemePalette, Color> strong;

        Hue(Function<ThemePalette, Color> soft, Function<ThemePalette, Color> strong) {
            this.soft = soft;
            this.strong = strong;
        }

        public Color soft() {
            return soft.apply(ThemeManager.palette());
        }

        public Color strong() {
            return strong.apply(ThemeManager.palette());
        }
    }

    private Ui() {
    }

    // ---------------------------------------------------------------- buttons

    /** Filled, pill-shaped call-to-action in the main accent colour. */
    public static JButton primary(String text) {
        return filled(new JButton(text), Hue.LAVENDER);
    }

    /** Filled pill button in a chosen hue. */
    public static <T extends AbstractButton> T filled(T button, Hue hue) {
        return ThemeManager.style(button, b -> {
            ThemePalette p = ThemeManager.palette();
            Color base = hue.strong();
            b.putClientProperty(FlatClientProperties.STYLE,
                    "arc: 999; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0; font: bold;"
                            + " margin: 7,18,7,18;"
                            + " background: " + hex(base) + ";"
                            + " foreground: " + hex(p.onAccent()) + ";"
                            + " hoverBackground: " + hex(mix(base, p.dark() ? Color.WHITE : Color.BLACK, 0.08)) + ";"
                            + " pressedBackground: " + hex(mix(base, p.dark() ? Color.WHITE : Color.BLACK, 0.16)) + ";"
                            + " disabledBackground: " + hex(p.surfaceAlt()) + ";"
                            + " disabledText: " + hex(p.textDim()));
        });
    }

    /** Outlined pill button on the surface colour. */
    public static JButton secondary(String text) {
        return ThemeManager.style(new JButton(text), b -> {
            ThemePalette p = ThemeManager.palette();
            b.putClientProperty(FlatClientProperties.STYLE,
                    "arc: 999; focusWidth: 0; innerFocusWidth: 0; margin: 7,16,7,16;"
                            + " background: " + hex(p.surface()) + ";"
                            + " foreground: " + hex(p.text()) + ";"
                            + " borderColor: " + hex(p.border()) + ";"
                            + " hoverBorderColor: " + hex(p.lavenderStrong()) + ";"
                            + " hoverBackground: " + hex(p.lavender()) + ";"
                            + " pressedBackground: " + hex(mix(p.lavender(), p.lavenderStrong(), 0.25)));
        });
    }

    /** Borderless toolbar-style button that only shows a pastel fill on hover. */
    public static <T extends AbstractButton> T ghost(T button) {
        return ThemeManager.style(button, b -> {
            ThemePalette p = ThemeManager.palette();
            b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
            b.putClientProperty(FlatClientProperties.STYLE,
                    "arc: 12; margin: 5,10,5,10;"
                            + " foreground: " + hex(p.text()) + ";"
                            + " toolbar.hoverBackground: " + hex(p.lavender()) + ";"
                            + " toolbar.pressedBackground: " + hex(mix(p.lavender(), p.lavenderStrong(), 0.3)) + ";"
                            + " toolbar.selectedBackground: " + hex(p.lavender()));
        });
    }

    public static JButton ghost(String text) {
        return ghost(new JButton(text));
    }

    /** Outlined pill button in the rose hue, for destructive actions. */
    public static JButton danger(String text) {
        return ThemeManager.style(new JButton(text), b -> {
            ThemePalette p = ThemeManager.palette();
            b.putClientProperty(FlatClientProperties.STYLE,
                    "arc: 999; focusWidth: 0; innerFocusWidth: 0; margin: 7,16,7,16;"
                            + " background: " + hex(p.surface()) + ";"
                            + " foreground: " + hex(p.roseStrong()) + ";"
                            + " borderColor: " + hex(mix(p.border(), p.roseStrong(), 0.5)) + ";"
                            + " hoverBackground: " + hex(p.rose()) + ";"
                            + " pressedBackground: " + hex(mix(p.rose(), p.roseStrong(), 0.25)));
        });
    }

    // ---------------------------------------------------------------- labels

    /** Large bold heading. */
    public static JLabel title(String text, float size) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD, size));
        return ThemeManager.style(label, l -> l.setForeground(ThemeManager.palette().text()));
    }

    /** Small bold, letter-spaced caption in the accent colour, e.g. "OBJECTIVE". */
    public static JLabel eyebrow(String text) {
        JLabel label = new JLabel(text.toUpperCase());
        label.setFont(label.getFont().deriveFont(Font.BOLD, 11f));
        return ThemeManager.style(label, l -> l.setForeground(ThemeManager.palette().lavenderStrong()));
    }

    /** Regular text in the secondary colour. */
    public static JLabel dim(String text, float size) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.PLAIN, size));
        return ThemeManager.style(label, l -> l.setForeground(ThemeManager.palette().textDim()));
    }

    /** Regular text in the primary colour. */
    public static JLabel text(String text, float size, int style) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(style, size));
        return ThemeManager.style(label, l -> l.setForeground(ThemeManager.palette().text()));
    }

    /** Sets a label's foreground from the palette now and on every theme switch. */
    public static <T extends JComponent> T foreground(T component, Function<ThemePalette, Color> color) {
        return ThemeManager.style(component, c -> c.setForeground(color.apply(ThemeManager.palette())));
    }

    /** Sets an opaque component's background from the palette now and on every theme switch. */
    public static <T extends JComponent> T background(T component, Function<ThemePalette, Color> color) {
        return ThemeManager.style(component, c -> c.setBackground(color.apply(ThemeManager.palette())));
    }

    /** A rounded pill label: soft hue fill with strong-hue text. */
    public static Chip chip(String text, Hue hue) {
        return new Chip(text, hue);
    }

    /** Transparent panel, for layout-only containers. */
    public static JPanel clear(java.awt.LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    /** A borderless scroll pane whose viewport is transparent, for content on cards. */
    public static JScrollPane clearScroll(Component view) {
        JScrollPane scroll = new JScrollPane(view);
        // An explicit (non-UIResource) empty border survives look-and-feel switches; null does not.
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setViewportBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getHorizontalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    /** Status pill; change its text or hue at any time. */
    public static final class Chip extends JLabel {
        private Hue hue;

        Chip(String text, Hue hue) {
            super(text);
            this.hue = hue;
            setFont(getFont().deriveFont(Font.BOLD, 11f));
            setBorder(new EmptyBorder(3, 10, 3, 10));
            setOpaque(false);
            ThemeManager.style(this, c -> c.setForeground(c.hue.strong()));
        }

        public void setHue(Hue hue) {
            this.hue = hue;
            setForeground(hue.strong());
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(hue.soft());
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
