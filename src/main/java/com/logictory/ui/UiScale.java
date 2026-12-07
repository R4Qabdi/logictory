package com.logictory.ui;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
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
import java.util.WeakHashMap;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Applies baseline-aware whole-UI scaling to Swing components and layout geometry.
 *
 * <p>"Baseline-aware" means the first time a value (font, border, size, gap...)
 * is scaled, its original unscaled value is remembered (in a client property or
 * one of the static baseline maps). Every later call scales from that baseline
 * rather than from the current value, so switching 100% -> 150% -> 100% returns
 * to the exact original geometry instead of compounding rounding errors.
 *
 * <p>All methods must be called on the Event Dispatch Thread.
 */
public final class UiScale {
    /** Smallest supported scale, in percent. */
    static final int MIN_SCALE_PERCENT = 75;
    /** Largest supported scale, in percent. */
    static final int MAX_SCALE_PERCENT = 200;
    /** Unscaled ("100%") scale. */
    static final int DEFAULT_SCALE_PERCENT = 100;

    /** Unscaled minimum size of a top-level frame; scaled along with the rest of the UI. */
    static final int BASE_MIN_WINDOW_WIDTH = 760;
    static final int BASE_MIN_WINDOW_HEIGHT = 520;

    /** Unscaled scroll-bar unit increment, in pixels. */
    private static final int BASE_SCROLL_UNIT = 16;

    // Client-property keys under which each component's unscaled baseline values are stored.
    private static final String FONT_KEY = "logictory.base.font";
    private static final String BORDER_KEY = "logictory.base.border";
    private static final String PREF_KEY = "logictory.base.preferred";
    private static final String MIN_KEY = "logictory.base.minimum";
    private static final String MAX_KEY = "logictory.base.maximum";
    private static final String MARGIN_KEY = "logictory.base.margin";

    // Baselines for objects that have no client-property storage of their own.
    private static final Map<Window, Dimension> WINDOW_SIZE_BASELINES = new WeakHashMap<>();
    private static final Map<Container, Map<Component, GridBagConstraints>> GRIDBAG_BASELINES =
            new IdentityHashMap<>();
    /** Baseline {hgap, vgap} pairs keyed by layout-manager identity. */
    private static final Map<LayoutManager, int[]> LAYOUT_GAP_BASELINES = new IdentityHashMap<>();

    private static int currentScalePercent = DEFAULT_SCALE_PERCENT;

    /** Static utility; not instantiable. */
    private UiScale() {
    }

    /**
     * Scales {@code window} and its component tree to {@code scalePercent}
     * (clamped by {@link #normalize(int)}), remembering it as the current scale.
     * Relayout and repaint are deferred to a later EDT turn so all changes are
     * picked up in one pass.
     */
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

    /** Clamps a scale percentage into the supported {@code [75, 200]} range. */
    public static int normalize(int scalePercent) {
        return Math.max(MIN_SCALE_PERCENT, Math.min(MAX_SCALE_PERCENT, scalePercent));
    }

    /** Scales a pixel length by {@code scalePercent} (normalized), rounding to the nearest pixel. */
    public static int px(int basePixels, int scalePercent) {
        return (int) Math.round(basePixels * normalize(scalePercent) / 100f);
    }

    /** Returns the scale most recently passed to {@link #apply(Window, int)}, normalized. */
    public static int currentScalePercent() {
        return currentScalePercent;
    }

    /** Scales the window's font and, for frames, its size and minimum size, then re-centers it. */
    private static void applyWindow(Window window, int scalePercent) {
        applyFont(window, scalePercent);
        if (!(window instanceof JFrame frame)) {
            return;
        }
        Dimension base = WINDOW_SIZE_BASELINES.computeIfAbsent(frame, f -> new Dimension(f.getSize()));
        frame.setSize(scaleDimension(base, scalePercent));
        frame.setMinimumSize(scaleDimension(
                new Dimension(BASE_MIN_WINDOW_WIDTH, BASE_MIN_WINDOW_HEIGHT), scalePercent));
        frame.setLocationRelativeTo(null);
    }

    /**
     * Scales a container and its children.
     *
     * <p>NOTE: children are marked as visited <em>before</em> recursing, so the
     * recursive {@code applyContainer(child, ...)} call returns immediately. In
     * practice only the container itself and its direct children are scaled
     * (for a window: the window and its root pane). This is existing behavior
     * and is intentionally preserved here; changing it would freeze preferred
     * sizes across the whole tree and visibly alter the UI.
     */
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
            int unit = px(BASE_SCROLL_UNIT, scalePercent);
            scrollPane.getHorizontalScrollBar().setUnitIncrement(unit);
            scrollPane.getVerticalScrollBar().setUnitIncrement(unit);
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

    /** Scales the Swing-specific geometry of a component: border, sizes and text-field margin. */
    private static void applyJComponent(JComponent component, int scalePercent) {
        applyBorder(component, scalePercent);
        applyDimensions(component, scalePercent);
        if (component instanceof JTextField textField) {
            Insets base = (Insets) textField.getClientProperty(MARGIN_KEY);
            if (base == null) {
                base = textField.getMargin();
                textField.putClientProperty(MARGIN_KEY, (Insets) base.clone());
            }
            textField.setMargin(scaleInsets(base, scalePercent));
        }
    }

    /**
     * Scales a component's font. Swing components scale from a stored baseline;
     * plain AWT components have nowhere to store one, so they scale from their
     * current font.
     */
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
            component.setFont(font.deriveFont(font.getSize2D() * scalePercent / 100f));
        }
    }

    /** Replaces a component's border with a scaled copy of its baseline border, if it has one. */
    private static void applyBorder(JComponent component, int scalePercent) {
        Border base = (Border) component.getClientProperty(BORDER_KEY);
        if (base == null) {
            base = component.getBorder();
            component.putClientProperty(BORDER_KEY, base);
        }
        if (base == null) {
            return;
        }
        component.setBorder(scaleBorder(base, scalePercent));
    }

    /** Returns a scaled copy of the border's insets; unknown border types are returned unchanged. */
    private static Border scaleBorder(Border border, int scalePercent) {
        // NOTE: MatteBorder extends EmptyBorder, so matte borders are caught by
        // this first branch and become plain empty borders; the MatteBorder branch
        // below is unreachable. Kept as-is to preserve existing behavior.
        if (border instanceof EmptyBorder empty) {
            return new EmptyBorder(scaleInsets(empty.getBorderInsets(), scalePercent));
        }
        if (border instanceof MatteBorder matte) {
            return scaleMatteBorder(matte, scaleInsets(matte.getBorderInsets(), scalePercent));
        }
        if (border instanceof CompoundBorder compound) {
            return new CompoundBorder(
                    scaleBorder(compound.getOutsideBorder(), scalePercent),
                    scaleBorder(compound.getInsideBorder(), scalePercent));
        }
        return border;
    }

    /** Copies a solid-color matte border with new insets; tiled (icon) mattes degrade to empty space. */
    private static Border scaleMatteBorder(MatteBorder matte, Insets insets) {
        if (matte.getMatteColor() != null) {
            return new MatteBorder(insets.top, insets.left, insets.bottom, insets.right,
                    matte.getMatteColor());
        }
        return new EmptyBorder(insets);
    }

    /** Scales preferred, minimum and maximum sizes from their baselines. */
    private static void applyDimensions(JComponent component, int scalePercent) {
        Dimension prefBase = dimensionBaseline(component, PREF_KEY, component::getPreferredSize);
        Dimension minBase = dimensionBaseline(component, MIN_KEY, component::getMinimumSize);
        Dimension maxBase = dimensionBaseline(component, MAX_KEY, component::getMaximumSize);
        component.setPreferredSize(scaleDimension(prefBase, scalePercent));
        component.setMinimumSize(scaleDimension(minBase, scalePercent));
        component.setMaximumSize(scaleDimension(maxBase, scalePercent));
    }

    /** Returns the stored baseline under {@code key}, capturing (a copy of) the current value on first use. */
    private static Dimension dimensionBaseline(JComponent component, String key, Supplier<Dimension> current) {
        Dimension base = (Dimension) component.getClientProperty(key);
        if (base == null) {
            base = new Dimension(current.get());
            component.putClientProperty(key, base);
        }
        return base;
    }

    /** Scales the gaps of known layout managers and the insets/padding of grid-bag constraints. */
    private static void applyLayout(Container container, int scalePercent) {
        LayoutManager manager = container.getLayout();
        if (manager == null) {
            return;
        }
        switch (manager) {
            case BorderLayout layout -> scaleGaps(layout, layout.getHgap(), layout.getVgap(),
                    layout::setHgap, layout::setVgap, scalePercent);
            case CardLayout layout -> scaleGaps(layout, layout.getHgap(), layout.getVgap(),
                    layout::setHgap, layout::setVgap, scalePercent);
            case FlowLayout layout -> scaleGaps(layout, layout.getHgap(), layout.getVgap(),
                    layout::setHgap, layout::setVgap, scalePercent);
            case GridLayout layout -> scaleGaps(layout, layout.getHgap(), layout.getVgap(),
                    layout::setHgap, layout::setVgap, scalePercent);
            case GridBagLayout bag -> scaleGridBag(container, bag, scalePercent);
            default -> {
                // Other layout managers have no scalable geometry we know about.
            }
        }
    }

    /**
     * Sets a layout's horizontal and vertical gaps to scaled baselines. The
     * current gaps are recorded as the baseline only the first time the layout is seen.
     */
    private static void scaleGaps(LayoutManager layout, int currentHgap, int currentVgap,
                                  IntConsumer setHgap, IntConsumer setVgap, int scalePercent) {
        int[] base = LAYOUT_GAP_BASELINES.computeIfAbsent(layout,
                ignored -> new int[]{currentHgap, currentVgap});
        setHgap.accept(px(base[0], scalePercent));
        setVgap.accept(px(base[1], scalePercent));
    }

    /**
     * Rescales every child's grid-bag insets and internal padding. Baseline
     * constraints are snapshotted per container the first time it is seen.
     */
    private static void scaleGridBag(Container container, GridBagLayout bag, int scalePercent) {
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

    /**
     * Scales both axes of a dimension. {@link Integer#MAX_VALUE} means "unbounded"
     * (typical for maximum sizes) and is left untouched on that axis.
     */
    private static Dimension scaleDimension(Dimension base, int scalePercent) {
        if (base.width == Integer.MAX_VALUE) {
            return new Dimension(Integer.MAX_VALUE, px(base.height, scalePercent));
        }
        if (base.height == Integer.MAX_VALUE) {
            return new Dimension(px(base.width, scalePercent), Integer.MAX_VALUE);
        }
        return new Dimension(px(base.width, scalePercent), px(base.height, scalePercent));
    }

    /** Scales each side of an insets value. */
    private static Insets scaleInsets(Insets base, int scalePercent) {
        return new Insets(px(base.top, scalePercent), px(base.left, scalePercent),
                px(base.bottom, scalePercent), px(base.right, scalePercent));
    }
}
