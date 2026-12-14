package com.logictory.ui.theme;

/** Light or dark pastel appearance. */
public enum ThemeMode {
    LIGHT("Light"),
    DARK("Dark");

    private final String displayName;

    ThemeMode(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** The other mode; used by the quick toggle. */
    public ThemeMode toggled() {
        return this == LIGHT ? DARK : LIGHT;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
