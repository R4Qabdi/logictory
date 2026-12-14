package com.logictory.ui;

import com.logictory.ui.theme.ThemeManager;

import java.awt.Color;

/**
 * Shorthand for the current theme's pastel colours (see {@link ThemeManager}).
 *
 * <p>Each hue comes as a light fill (e.g. {@link #mint()}) for backgrounds and a
 * stronger companion (e.g. {@link #mintDark()}) for text, accents and borders drawn
 * on top of light surfaces. Values change with the theme, so read them when painting
 * or from a {@link ThemeManager#style styler}, never cache them in static fields.</p>
 */
public final class PastelPalette {
    private PastelPalette() {
    }

    /** Card, tile and side-panel surface. */
    public static Color cream() {
        return ThemeManager.palette().surface();
    }

    public static Color lavender() {
        return ThemeManager.palette().lavender();
    }

    public static Color lavenderDark() {
        return ThemeManager.palette().lavenderStrong();
    }

    public static Color mint() {
        return ThemeManager.palette().mint();
    }

    public static Color mintDark() {
        return ThemeManager.palette().mintStrong();
    }

    public static Color peach() {
        return ThemeManager.palette().peach();
    }

    public static Color peachDark() {
        return ThemeManager.palette().peachStrong();
    }

    public static Color rose() {
        return ThemeManager.palette().rose();
    }

    public static Color roseDark() {
        return ThemeManager.palette().roseStrong();
    }

    public static Color sky() {
        return ThemeManager.palette().sky();
    }

    public static Color skyDark() {
        return ThemeManager.palette().skyStrong();
    }

    public static Color text() {
        return ThemeManager.palette().text();
    }

    public static Color textDim() {
        return ThemeManager.palette().textDim();
    }

    public static Color border() {
        return ThemeManager.palette().border();
    }
}
