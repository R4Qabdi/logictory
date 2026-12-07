package com.logictory.ui;

import java.awt.Color;

/**
 * Shared colorful pastel design system for panels, controls, and status surfaces.
 *
 * <p>Each hue comes as a light fill (e.g. {@link #MINT}) for backgrounds and a
 * darker companion (e.g. {@link #MINT_DARK}) for text, accents and borders drawn
 * on top of light surfaces.
 */
public final class PastelPalette {
    /** Warm off-white used for cards, tiles and side panels. */
    public static final Color CREAM = new Color(0xfffdf8);

    // Light fills, each paired with a darker accent of the same hue.
    public static final Color LAVENDER = new Color(0xe8e1f1);
    public static final Color LAVENDER_DARK = new Color(0x9f91ad);
    public static final Color MINT = new Color(0xdceee5);
    public static final Color MINT_DARK = new Color(0x74a98e);
    public static final Color PEACH = new Color(0xf7dfca);
    public static final Color PEACH_DARK = new Color(0xb77e58);
    public static final Color ROSE = new Color(0xf3dedf);
    public static final Color ROSE_DARK = new Color(0xb56f78);
    public static final Color SKY = new Color(0xdcecf4);
    public static final Color SKY_DARK = new Color(0x668fa3);

    /** Primary text color. */
    public static final Color TEXT = new Color(0x574f63);
    /** Secondary / hint text color. */
    public static final Color TEXT_DIM = new Color(0x81778e);
    /** Hairline borders and dividers. */
    public static final Color BORDER = new Color(0xd7cde2);

    /** Constants holder; not instantiable. */
    private PastelPalette() {
    }
}
