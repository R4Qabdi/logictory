package com.logictory.prefs;

import com.logictory.ui.freeplay.WireStyle;
import com.logictory.ui.theme.ThemeMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Loading, saving and per-value fallback behaviour of {@link PreferencesStore}. */
class PreferencesStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void missingFileLoadsDefaults() {
        PreferencesStore store = new PreferencesStore(tempDir.resolve("preferences.properties"));

        assertEquals(AppPreferences.defaults(), store.load());
        assertFalse(Files.exists(tempDir.resolve("preferences.properties")));
    }

    @Test
    void savedPreferencesRoundTrip() throws IOException {
        Path file = tempDir.resolve("nested/preferences.properties");
        PreferencesStore store = new PreferencesStore(file);
        AppPreferences preferences = new AppPreferences(WireStyle.BEZIER, false, false, 125);

        store.save(preferences);

        assertEquals(preferences, store.load());
    }

    @Test
    void invalidValuesFallBackToDefaults() throws IOException {
        // Unparseable values use defaults; an out-of-range scale is clamped rather than reset.
        Path file = tempDir.resolve("preferences.properties");
        Files.writeString(file, "wireStyle=UNKNOWN\nshowGrid=not-a-boolean\nuiScalePercent=999\n");

        AppPreferences preferences = new PreferencesStore(file).load();

        assertEquals(WireStyle.SQUARE, preferences.wireStyle());
        assertEquals(true, preferences.showGrid());
        assertEquals(true, preferences.snapToGrid());
        assertEquals(200, preferences.uiScalePercent());
    }

    @Test
    void themeRoundTripsAndUnknownThemeFallsBackToLight() throws IOException {
        Path file = tempDir.resolve("preferences.properties");
        PreferencesStore store = new PreferencesStore(file);
        AppPreferences dark = AppPreferences.defaults().withTheme(ThemeMode.DARK);

        store.save(dark);
        assertEquals(ThemeMode.DARK, store.load().theme());

        Files.writeString(file, "theme=NEON\n");
        assertEquals(ThemeMode.LIGHT, store.load().theme());
    }

    @Test
    void boardChangesKeepTheThemeAndScale() {
        AppPreferences dark = new AppPreferences(WireStyle.SQUARE, true, true, 150, ThemeMode.DARK);

        AppPreferences changed = dark.withBoard(WireStyle.BEZIER, false, false);

        assertEquals(ThemeMode.DARK, changed.theme());
        assertEquals(150, changed.uiScalePercent());
        assertEquals(WireStyle.BEZIER, changed.wireStyle());
    }
}
