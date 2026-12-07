package com.logictory.prefs;

import com.logictory.ui.freeplay.WireStyle;

/**
 * User-adjustable application and board preferences.
 *
 * @param wireStyle      how wires are drawn; {@code null} becomes {@link WireStyle#SQUARE}
 * @param showGrid       whether the board background grid is painted
 * @param snapToGrid     whether dragged gates snap to the grid
 * @param uiScalePercent interface zoom, clamped to {@value #MIN_UI_SCALE_PERCENT}..{@value #MAX_UI_SCALE_PERCENT}
 */
public record AppPreferences(WireStyle wireStyle, boolean showGrid, boolean snapToGrid, int uiScalePercent) {
    /** Smallest allowed interface scale. */
    public static final int MIN_UI_SCALE_PERCENT = 75;
    /** Largest allowed interface scale. */
    public static final int MAX_UI_SCALE_PERCENT = 200;
    /** Interface scale used when none is configured. */
    public static final int DEFAULT_UI_SCALE_PERCENT = 100;

    /** Normalises out-of-range values instead of rejecting them. */
    public AppPreferences {
        wireStyle = wireStyle == null ? WireStyle.SQUARE : wireStyle;
        uiScalePercent = Math.max(MIN_UI_SCALE_PERCENT, Math.min(MAX_UI_SCALE_PERCENT, uiScalePercent));
    }

    /** Creates preferences with the default interface scale. */
    public AppPreferences(WireStyle wireStyle, boolean showGrid, boolean snapToGrid) {
        this(wireStyle, showGrid, snapToGrid, DEFAULT_UI_SCALE_PERCENT);
    }

    /** Square wires, grid shown, snapping on, 100% scale. */
    public static AppPreferences defaults() {
        return new AppPreferences(WireStyle.SQUARE, true, true, DEFAULT_UI_SCALE_PERCENT);
    }
}
