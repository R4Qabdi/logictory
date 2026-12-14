package com.logictory.ui;

import com.logictory.game.CircuitState;
import com.logictory.level.Level;

/**
 * What a {@link LevelPlayPanel} does around the board: where Back goes, what happens
 * when the level is solved, and which level comes next. Lets one board serve the
 * campaign, the editor's Test &amp; Verify, and community levels.
 */
public interface PlayMode {
    /** Text after the arrow on the Back button, e.g. "Levels". */
    String backLabel();

    /** Leaves the board. */
    void back();

    /**
     * Called once the board matches every goal row.
     *
     * @param solution snapshot of the solving board (inputs switched off)
     * @return the message to show in the status bar
     */
    String solved(Level level, CircuitState solution);

    /** The level the Next button opens, or {@code null} for none. */
    default Level next(Level level) {
        return null;
    }

    /** Small caption above the level name. */
    default String eyebrow(Level level) {
        return level.category().displayName() + "  /  Level " + level.displayNumber();
    }

    /** Whether the schematics dialog may offer the Online tab. */
    default boolean allowsOnlineSchematics(Level level) {
        return true;
    }
}
