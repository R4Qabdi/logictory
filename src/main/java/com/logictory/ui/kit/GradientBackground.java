package com.logictory.ui.kit;

import com.logictory.ui.theme.ThemeManager;
import com.logictory.ui.theme.ThemePalette;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;

/**
 * Soft diagonal pastel gradient with a few blurred colour "blobs", painted behind the
 * menu-style screens. Colours come from the current palette on every paint.
 */
public class GradientBackground extends JPanel {
    public GradientBackground(LayoutManager layout) {
        super(layout);
        setOpaque(true);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        ThemePalette p = ThemeManager.palette();
        int w = getWidth();
        int h = getHeight();
        g2.setPaint(new GradientPaint(0, 0, p.gradientA(), w, h, p.gradientC()));
        g2.fillRect(0, 0, w, h);
        blob(g2, w * 0.85f, h * 0.15f, Math.max(w, h) * 0.45f, p.gradientB());
        blob(g2, w * 0.10f, h * 0.90f, Math.max(w, h) * 0.40f, p.dark() ? p.lavender() : p.peach());
        blob(g2, w * 0.15f, h * 0.10f, Math.max(w, h) * 0.30f, p.dark() ? p.sky() : p.rose());
        g2.dispose();
    }

    private static void blob(Graphics2D g2, float cx, float cy, float radius, Color color) {
        if (radius <= 0) {
            return;
        }
        Color center = ThemePalette.alpha(color, 170);
        Color edge = ThemePalette.alpha(color, 0);
        g2.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), radius,
                new float[]{0f, 1f}, new Color[]{center, edge}));
        g2.fillOval((int) (cx - radius), (int) (cy - radius), (int) (radius * 2), (int) (radius * 2));
    }
}
