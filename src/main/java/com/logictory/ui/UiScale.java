package com.logictory.ui;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Window;
import java.util.IdentityHashMap;
import java.util.Map;

/** Applies baseline-aware whole-UI scaling to Swing components and layout geometry. */
public final class UiScale {
    private static final String FONT_KEY = "logictory.base.font";
    private static final String BORDER_KEY = "logictory.base.border";
    private static final String PREF_KEY = "logictory.base.preferred";
    private static final String MIN_KEY = "logictory.base.minimum";
    private static final String MAX_KEY = "logictory.base.maximum";

    private static final Map<Window, Dimension> WINDOW_SIZE_BASELINES = new java.util.WeakHashMap<>();
    private static final Map<Container, Map<Component, GridBagConstraints>> GRIDBAG_BASELINES =
            new java.util.IdentityHashMap<>();
    private static final Map<LayoutManager, int[]> LAYOUT_GAP_BASELINES =
            new java.util.IdentityHashMap<>();

    private static int currentScalePercent = 100;

    private UiScale() {
    }

    public static void apply(Window window, int scalePercent) {
        int scale = normalize(scalePercent);
        currentScalePercent = scale;
        IdentityHashMap<Component, Boolean> visited = new IdentityHashMap<>();
        applyWindow(window, scale);
        applyContainer(window, scale, visited);
        SwingUtilities.invokeLater(() -> {
            window.revalidate();
            window.repaint();
        });
    }

    public static int normalize(int scalePercent) {
        return Math.max(75, Math.min(200, scalePercent));
    }

    public static int px(int basePixels, int scalePercent) {
        return (int) Math.round(basePixels * normalize(scalePercent) / 100f);
    }

    private static void applyWindow(Window window, int scalePercent) {
        applyFont(window, scalePercent);
        if (!(window instanceof javax.swing.JFrame frame)) {
            return;
        }
        Dimension base = WINDOW_SIZE_BASELINES.get(frame);
        if (base == null) {
            base = new Dimension(frame.getSize());
            WINDOW_SIZE_BASELINES.put(frame, base);
        }
        frame.setSize(scaleDimension(base, scalePercent));
        frame.setMinimumSize(scaleDimension(new Dimension(760, 520), scalePercent));
        frame.setLocationRelativeTo(null);
    }

    private static void applyContainer(Container container, int scalePercent,
                                       IdentityHashMap<Component, Boolean> visited) {
        if (visited.put(container, Boolean.TRUE) != null) {
            return;
        }
        applyFont(container, scalePercent);
        applyLayout(container, scalePercent);

        if (container instanceof JComponent jc) {
            applyJComponent(jc, scalePercent);
        }

        if (container instanceof JScrollPane scrollPane) {
            scrollPane.getHorizontalScrollBar().setUnitIncrement(px(16, scalePercent));
            scrollPane.getVerticalScrollBar().setUnitIncrement(px(16, scalePercent));
        }

        for (Component component : container.getComponents()) {
            if (visited.put(component, Boolean.TRUE) == null) {
                applyFont(component, scalePercent);
                if (component instanceof JComponent jc) {
                    applyJComponent(jc, scalePercent);
                }
                if (component instanceof Container child) {
                    applyContainer(child, scalePercent, visited);
                }
            }
        }
    }

    private static void applyJComponent(JComponent component, int scalePercent) {
        applyBorder(component, scalePercent);
        applyDimensions(component, scalePercent);
        if (component instanceof JTextField textField) {
            Insets base = (Insets) textField.getClientProperty("logictory.base.margin");
            if (base == null) {
                base = textField.getMargin();
                textField.putClientProperty("logictory.base.margin", (Insets) base.clone());
            }
            textField.setMargin(scaleInsets(base, scalePercent));
        }
    }

    private static void applyFont(Component component, int scalePercent) {
        Font font = component.getFont();
        if (font == null) {
            return;
        }
        if (component instanceof JComponent jc) {
            Font base = (Font) jc.getClientProperty(FONT_KEY);
            if (base == null) {
                base = font;
                jc.putClientProperty(FONT_KEY, base);
            }
            jc.setFont(base.deriveFont(base.getStyle(), base.getSize2D() * scalePercent / 100f));
        } else {
            font = font.deriveFont(font.getSize2D() * scalePercent / 100f);
            component.setFont(font);
        }
    }

    private static void applyBorder(JComponent component, int scalePercent) {
        javax.swing.border.Border border = component.getBorder();
        javax.swing.border.Border base = (javax.swing.border.Border) component.getClientProperty(BORDER_KEY);
        if (base == null) {
            base = border;
            component.putClientProperty(BORDER_KEY, base);
        }
        if (base == null) {
            return;
        }
        component.setBorder(scaleBorder(base, scalePercent));
    }

    private static javax.swing.border.Border scaleBorder(javax.swing.border.Border border, int scalePercent) {
        if (border instanceof EmptyBorder empty) {
            Insets insets = empty.getBorderInsets();
            return new EmptyBorder(scaleInsets(insets, scalePercent));
        }
        if (border instanceof MatteBorder matte) {
            Insets insets = matte.getBorderInsets();
            return BorderFactoryMatte.copy(matte, scaleInsets(insets, scalePercent), scalePercent);
        }
        if (border instanceof CompoundBorder compound) {
            return new CompoundBorder(
                    scaleBorder(compound.getOutsideBorder(), scalePercent),
                    scaleBorder(compound.getInsideBorder(), scalePercent));
        }
        return border;
    }

    private static void applyDimensions(JComponent component, int scalePercent) {
        Dimension prefBase = (Dimension) component.getClientProperty(PREF_KEY);
        if (prefBase == null) {
            prefBase = component.getPreferredSize();
            component.putClientProperty(PREF_KEY, new Dimension(prefBase));
        }
        Dimension minBase = (Dimension) component.getClientProperty(MIN_KEY);
        if (minBase == null) {
            minBase = component.getMinimumSize();
            component.putClientProperty(MIN_KEY, new Dimension(minBase));
        }
        Dimension maxBase = (Dimension) component.getClientProperty(MAX_KEY);
        if (maxBase == null) {
            maxBase = component.getMaximumSize();
            component.putClientProperty(MAX_KEY, new Dimension(maxBase));
        }
        component.setPreferredSize(scaleDimension(prefBase, scalePercent));
        component.setMinimumSize(scaleDimension(minBase, scalePercent));
        component.setMaximumSize(scaleDimension(maxBase, scalePercent));
    }

    private static void applyLayout(Container container, int scalePercent) {
        LayoutManager manager = container.getLayout();
        if (manager == null) {
            return;
        }
        if (manager instanceof BorderLayout border) {
            int[] gap = LAYOUT_GAP_BASELINES.computeIfAbsent(manager,
                    ignored -> new int[]{border.getHgap(), border.getVgap()});
            border.setHgap(px(gap[0], scalePercent));
            border.setVgap(px(gap[1], scalePercent));
        } else if (manager instanceof CardLayout card) {
            int[] gap = LAYOUT_GAP_BASELINES.computeIfAbsent(manager,
                    ignored -> new int[]{card.getHgap(), card.getVgap()});
            card.setHgap(px(gap[0], scalePercent));
            card.setVgap(px(gap[1], scalePercent));
        } else if (manager instanceof FlowLayout flow) {
            int[] gap = LAYOUT_GAP_BASELINES.computeIfAbsent(manager,
                    ignored -> new int[]{flow.getHgap(), flow.getVgap()});
            flow.setHgap(px(gap[0], scalePercent));
            flow.setVgap(px(gap[1], scalePercent));
        } else if (manager instanceof GridLayout grid) {
            int[] gap = LAYOUT_GAP_BASELINES.computeIfAbsent(manager,
                    ignored -> new int[]{grid.getHgap(), grid.getVgap()});
            grid.setHgap(px(gap[0], scalePercent));
            grid.setVgap(px(gap[1], scalePercent));
        } else if (manager instanceof GridBagLayout bag) {
            Map<Component, GridBagConstraints> base = GRIDBAG_BASELINES.get(container);
            if (base == null) {
                base = new IdentityHashMap<>();
                GRIDBAG_BASELINES.put(container, base);
                for (Component child : container.getComponents()) {
                    base.put(child, (GridBagConstraints) bag.getConstraints(child).clone());
                }
            }
            for (Map.Entry<Component, GridBagConstraints> entry : base.entrySet()) {
                GridBagConstraints scaled = (GridBagConstraints) entry.getValue().clone();
                scaled.insets = scaleInsets(scaled.insets, scalePercent);
                scaled.ipadx = px(scaled.ipadx, scalePercent);
                scaled.ipady = px(scaled.ipady, scalePercent);
                bag.setConstraints(entry.getKey(), scaled);
            }
        }
    }

    private static Dimension scaleDimension(Dimension base, int scalePercent) {
        if (base.width == Integer.MAX_VALUE) {
            return new Dimension(Integer.MAX_VALUE, px(base.height, scalePercent));
        }
        if (base.height == Integer.MAX_VALUE) {
            return new Dimension(px(base.width, scalePercent), Integer.MAX_VALUE);
        }
        return new Dimension(px(base.width, scalePercent), px(base.height, scalePercent));
    }

    private static Insets scaleInsets(Insets base, int scalePercent) {
        return new Insets(px(base.top, scalePercent), px(base.left, scalePercent),
                px(base.bottom, scalePercent), px(base.right, scalePercent));
    }

    public static int currentScalePercent() {
        return currentScalePercent;
    }

    private static final class BorderFactoryMatte {
        private static javax.swing.border.Border copy(MatteBorder matte, Insets insets, int scalePercent) {
            if (matte.getMatteColor() != null) {
                return new MatteBorder(insets.top, insets.left, insets.bottom, insets.right,
                        matte.getMatteColor());
            }
            return new EmptyBorder(insets);
        }
    }
}
