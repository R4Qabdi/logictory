package com.logictory.ui.theme;

import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Palette selection and styler re-application in {@link ThemeManager}. */
class ThemeManagerTest {

    @Test
    void eachModeHasItsOwnPalette() {
        assertSame(ThemePalette.LIGHT, ThemeManager.paletteFor(ThemeMode.LIGHT));
        assertSame(ThemePalette.DARK, ThemeManager.paletteFor(ThemeMode.DARK));
        assertNotEquals(ThemePalette.LIGHT.background(), ThemePalette.DARK.background());
        assertEquals(ThemeMode.LIGHT, ThemeMode.DARK.toggled());
    }

    @Test
    void restyleReRunsStylersOnNestedComponents() {
        AtomicInteger runs = new AtomicInteger();
        JPanel parent = new JPanel();
        JLabel child = ThemeManager.style(new JLabel(), label -> runs.incrementAndGet());
        parent.add(child);
        assertEquals(1, runs.get());

        ThemeManager.restyle(parent);

        assertEquals(2, runs.get());
    }

    @Test
    void hexFormatsColours() {
        assertEquals("#0a0b0c", ThemePalette.hex(new java.awt.Color(10, 11, 12)));
    }
}
