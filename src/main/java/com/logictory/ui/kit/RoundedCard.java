package com.logictory.ui.kit;

import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.util.function.Function;

/**
 * A rounded "card" surface with a soft drop shadow and hairline border. The fill colour
 * is looked up from the current palette on every paint, so cards follow the theme.
 */
public class RoundedCard extends JPanel {
    /** Space reserved around the card body for the shadow. */
    public static final int SHADOW = 6;
    private static final int ARC = 22;

    private final Function<ThemePalette, Color> fill;
    private final boolean shadow;

    /** A card on the palette's surface colour, with shadow. */
    public RoundedCard(LayoutManager layout) {
        this(layout, ThemePalette::surface, true);
    }

    /**
     * @param fill   picks the fill colour from the current palette
     * @param shadow whether to paint a drop shadow (and reserve space for it)
     */
    public RoundedCard(LayoutManager layout, Function<ThemePalette, Color> fill, boolean shadow) {
        super(layout);
        this.fill = fill;
        this.shadow = shadow;
        setOpaque(false);
        int s = shadow ? SHADOW : 0;
        setBorder(new EmptyBorder(16 + s / 2, 18 + s / 2, 16 + s, 18 + s / 2));
    }

    /** Sets the inner padding (the shadow allowance is added on top). */
    public RoundedCard padding(int top, int left, int bottom, int right) {
        int s = shadow ? SHADOW : 0;
        setBorder(new EmptyBorder(top + s / 2, left + s / 2, bottom + s, right + s / 2));
        return this;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        ThemePalette p = ThemeManager.palette();
        int s = shadow ? SHADOW : 0;
        int x = s / 2;
        int y = s / 2;
        int w = getWidth() - s - 1;
        int h = getHeight() - s - 1;
        if (shadow) {
            Color shade = p.shadow();
            for (int i = s; i > 0; i--) {
                int alpha = shade.getAlpha() * (s - i + 1) / (s * 3);
                g2.setColor(ThemePalette.alpha(shade, alpha));
                g2.fillRoundRect(x - i / 2 + 1, y + i / 2 + 1, w + i, h + i, ARC + i, ARC + i);
            }
        }
        g2.setColor(fill.apply(p));
        g2.fillRoundRect(x, y, w, h, ARC, ARC);
        g2.setColor(p.border());
        g2.drawRoundRect(x, y, w, h, ARC, ARC);
        g2.dispose();
        super.paintComponent(g);
    }
}
