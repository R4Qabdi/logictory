package com.logictory.prefs;

import com.logictory.ui.freeplay.WireStyle;
import com.logictory.ui.theme.ThemeMode;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Loads and saves preferences in {@code ~/.logictory/preferences.properties}.
 * Missing or unreadable files fall back to the defaults so startup never fails;
 * likewise each individual invalid value falls back to its own default.
 */
public final class PreferencesStore {
    // Property keys; these are persisted, so do not rename them.
    private static final String WIRE_STYLE = "wireStyle";
    private static final String SHOW_GRID = "showGrid";
    private static final String SNAP_TO_GRID = "snapToGrid";
    private static final String UI_SCALE_PERCENT = "uiScalePercent";
    private static final String THEME = "theme";

    private static final String FILE_COMMENT = "Logictory preferences";

    private final Path file;

    /** Uses the default preferences file in the user's home directory. */
    public PreferencesStore() {
        this(Path.of(System.getProperty("user.home"), ".logictory", "preferences.properties"));
    }

    public PreferencesStore(Path file) {
        this.file = file;
    }

    /** Reads the stored preferences, never failing: problems yield defaults. */
    public AppPreferences load() {
        if (!Files.isRegularFile(file)) {
            return AppPreferences.defaults();
        }
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            properties.load(in);
        } catch (IOException e) {
            return AppPreferences.defaults();
        }

        AppPreferences defaults = AppPreferences.defaults();
        return new AppPreferences(
                wireStyleValue(properties, defaults.wireStyle()),
                booleanValue(properties, SHOW_GRID, defaults.showGrid()),
                booleanValue(properties, SNAP_TO_GRID, defaults.snapToGrid()),
                // Out-of-range values are clamped by the AppPreferences constructor.
                intValue(properties, UI_SCALE_PERCENT, defaults.uiScalePercent()),
                enumValue(properties, THEME, ThemeMode.class, defaults.theme()));
    }

    /** Writes the preferences, creating the parent directory if needed. */
    public void save(AppPreferences preferences) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Properties properties = new Properties();
        properties.setProperty(WIRE_STYLE, preferences.wireStyle().name());
        properties.setProperty(SHOW_GRID, Boolean.toString(preferences.showGrid()));
        properties.setProperty(SNAP_TO_GRID, Boolean.toString(preferences.snapToGrid()));
        properties.setProperty(UI_SCALE_PERCENT, Integer.toString(preferences.uiScalePercent()));
        properties.setProperty(THEME, preferences.theme().name());
        try (OutputStream out = Files.newOutputStream(file)) {
            properties.store(out, FILE_COMMENT);
        }
    }

    /** Parses the stored enum constant name (case-sensitive). */
    private static WireStyle wireStyleValue(Properties properties, WireStyle fallback) {
        String value = properties.getProperty(WIRE_STYLE);
        if (value == null) {
            return fallback;
        }
        try {
            return WireStyle.valueOf(value);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    /** Parses a stored enum constant name (case-sensitive), falling back on anything unknown. */
    private static <E extends Enum<E>> E enumValue(Properties properties, String key, Class<E> type, E fallback) {
        String value = properties.getProperty(key);
        if (value == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    /** Unlike {@link Boolean#parseBoolean}, anything other than true/false yields the fallback. */
    private static boolean booleanValue(Properties properties, String key, boolean fallback) {
        String value = properties.getProperty(key);
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        return fallback;
    }

    private static int intValue(Properties properties, String key, int fallback) {
        String value = properties.getProperty(key);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
