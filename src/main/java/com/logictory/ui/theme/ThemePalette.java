package com.logictory.ui.theme;

import java.awt.Color;

/**
 * Every colour the app paints with, by role. Each pastel hue has a soft fill (for
 * backgrounds) and a strong companion (for text, accents and borders on that fill).
 */
public record ThemePalette(
        boolean dark,
        // surfaces
        Color background, Color surface, Color surfaceAlt, Color border,
        Color text, Color textDim, Color onAccent,
        // hues
        Color lavender, Color lavenderStrong,
        Color mint, Color mintStrong,
        Color peach, Color peachStrong,
        Color rose, Color roseStrong,
        Color sky, Color skyStrong,
        // decorative gradient behind menus
        Color gradientA, Color gradientB, Color gradientC,
        // circuit board
        Color board, Color gridMinor, Color gridMajor,
        Color wireOn, Color wireOff, Color ledOff, Color shadow, Color marquee,
        Color gateBody, Color gateBorder, Color inputBody, Color inputBorder,
        Color outputBody, Color outputBorder, Color port) {

    /** Main accent: buttons, focus, selection. */
    public Color accent() {
        return lavenderStrong;
    }

    public Color success() {
        return mintStrong;
    }

    public Color warning() {
        return peachStrong;
    }

    public Color error() {
        return roseStrong;
    }

    public static final ThemePalette LIGHT = new ThemePalette(
            false,
            rgb(0xf6f2fb), rgb(0xfffdfc), rgb(0xf1ebf8), rgb(0xe3d9ee),
            rgb(0x4a4358), rgb(0x8a8198), rgb(0xffffff),
            rgb(0xebe3f8), rgb(0x9a85cc),
            rgb(0xdaf1e5), rgb(0x56a983),
            rgb(0xfce5d2), rgb(0xcf895a),
            rgb(0xf9dfe5), rgb(0xcf6f84),
            rgb(0xdbedf8), rgb(0x5a99bf),
            rgb(0xf1e6fb), rgb(0xe2f0fb), rgb(0xe3f6ec),
            rgb(0xfbf9fd), rgb(0xf0eaf6), rgb(0xe2d8ee),
            rgb(0x56a983), rgb(0xbbb0cd), rgb(0xcfc6db), new Color(80, 60, 120, 38),
            new Color(0x9a, 0x85, 0xcc, 40),
            rgb(0xefe8fa), rgb(0xc5b6e2), rgb(0xdaf1e5), rgb(0x8cc8a9),
            rgb(0xf9dfe5), rgb(0xdea1af), rgb(0xffffff));

    public static final ThemePalette DARK = new ThemePalette(
            true,
            rgb(0x1d1b27), rgb(0x272435), rgb(0x302c40), rgb(0x3f3953),
            rgb(0xede7f6), rgb(0xa69eb8), rgb(0x1d1b27),
            rgb(0x3a3356), rgb(0xbba8f2),
            rgb(0x253f36), rgb(0x82d4ab),
            rgb(0x47372d), rgb(0xf1b88f),
            rgb(0x48303b), rgb(0xf29aad),
            rgb(0x26394a), rgb(0x8cc6e8),
            rgb(0x2a2340), rgb(0x1f2a3c), rgb(0x1e3230),
            rgb(0x1a1823), rgb(0x232030), rgb(0x2e2a3d),
            rgb(0x82d4ab), rgb(0x5f5876), rgb(0x4a4459), new Color(0, 0, 0, 110),
            new Color(0xbb, 0xa8, 0xf2, 40),
            rgb(0x35304b), rgb(0x7568a8), rgb(0x24413a), rgb(0x5fae8a),
            rgb(0x4a2f3b), rgb(0xc07487), rgb(0x2b2738));

    private static Color rgb(int value) {
        return new Color(value);
    }

    /** The colour as {@code #rrggbb}, for FlatLaf style strings. */
    public static String hex(Color color) {
        return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
    }

    /** Blends {@code a} toward {@code b}; {@code t} = 0 gives a, 1 gives b. Alpha is taken from a. */
    public static Color mix(Color a, Color b, double t) {
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                a.getAlpha());
    }

    /** {@code color} with the given alpha (0-255). */
    public static Color alpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }
}
