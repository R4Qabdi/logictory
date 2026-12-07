package com.logictory.level;

/** The three local campaign chapters, each shown as its own tab. */
public enum LevelCategory {
    BASIC("Basic"),
    COMBINATION("Combination"),
    CHALLENGES("Challenges");

    private final String displayName;

    LevelCategory(String displayName) {
        this.displayName = displayName;
    }

    /** Tab title shown to the player. */
    public String displayName() {
        return displayName;
    }
}
