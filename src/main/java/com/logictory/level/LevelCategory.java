package com.logictory.level;

import java.util.List;

/** Level chapters: the four campaign chapters, each its own tab, plus player-made levels. */
public enum LevelCategory {
    BASIC("Basic"),
    INTERMEDIATE("Intermediate"),
    COMBINATION("Combination"),
    CHALLENGES("Challenges"),
    /** Levels built in the level editor or downloaded from the online catalog. */
    CUSTOM("Custom");

    private static final List<LevelCategory> CAMPAIGN = List.of(BASIC, INTERMEDIATE, COMBINATION, CHALLENGES);

    private final String displayName;

    LevelCategory(String displayName) {
        this.displayName = displayName;
    }

    /** Tab title shown to the player. */
    public String displayName() {
        return displayName;
    }

    /** The campaign chapters, in play order (excludes {@link #CUSTOM}). */
    public static List<LevelCategory> campaign() {
        return CAMPAIGN;
    }
}
