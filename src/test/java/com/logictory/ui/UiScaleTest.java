package com.logictory.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tests for the pure scaling math in {@link UiScale} (no Swing components needed). */
class UiScaleTest {
    @Test
    void normalizesScaleBounds() {
        assertEquals(75, UiScale.normalize(50));
        assertEquals(100, UiScale.normalize(100));
        assertEquals(200, UiScale.normalize(300));
    }

    @Test
    void scalesPixelsWithoutChangingTheBaselineValue() {
        // Results are rounded to the nearest pixel (12.5 -> 13, 7.5 -> 8).
        assertEquals(10, UiScale.px(10, 100));
        assertEquals(13, UiScale.px(10, 125));
        assertEquals(20, UiScale.px(10, 200));
        assertEquals(8, UiScale.px(10, 75));
    }
}
