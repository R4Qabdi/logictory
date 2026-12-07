package com.logictory.prefs;

import com.logictory.ui.freeplay.WireStyle;

/** User-adjustable application and board preferences. */
public record AppPreferences(WireStyle wireStyle, boolean showGrid, boolean snapToGrid, int uiScalePercent) {
    public AppPreferences {
        wireStyle = wireStyle == null ? WireStyle.SQUARE : wireStyle;
        uiScalePercent = Math.max(75, Math.min(200, uiScalePercent));
    }

    public AppPreferences(WireStyle wireStyle, boolean showGrid, boolean snapToGrid) {
        this(wireStyle, showGrid, snapToGrid, 100);
    }

    public static AppPreferences defaults() {
        return new AppPreferences(WireStyle.SQUARE, true, true, 100);
    }
}
