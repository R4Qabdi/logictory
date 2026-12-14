package com.logictory.ui;

import com.logictory.auth.UserSession;
import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelCategory;
import com.logictory.level.ProgressStore;
import com.logictory.prefs.AppPreferences;
import com.logictory.ui.freeplay.WireStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import java.nio.file.Path;

import static com.logictory.ui.SwingTestSupport.button;
import static com.logictory.ui.SwingTestSupport.find;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for {@link LevelPlayPanel}, built and inspected on the EDT. */
class LevelPlayPanelTest {

    @TempDir
    Path tempDir;

    @Test
    void openingALevelShowsItsGoalTableAndActions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LevelPlayPanel panel = newPanel();

            panel.open(LevelCatalog.level(LevelCategory.BASIC, 1));

            // BASIC 1 has one input and one output: a 2-cell header row plus two 2-cell data rows.
            JComponent goal = find(panel, JComponent.class, "goal-table-grid");
            assertEquals(6, goal.getComponentCount());
            assertTrue(button(panel, "level-test").isEnabled());
            assertFalse(button(panel, "level-next").isEnabled());
        });
    }

    @Test
    void levelPlayExposesPreferencesSchematicsAndPasteActions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LevelPlayPanel panel = newPanel();

            panel.open(LevelCatalog.level(LevelCategory.BASIC, 1));

            assertTrue(button(panel, "level-preferences").isEnabled());
            assertTrue(button(panel, "level-schematics").isEnabled());
            assertTrue(button(panel, "level-paste").isEnabled());
        });
    }

    @Test
    void levelPreferencesApplyImmediatelyAndOnlineSchematicsRequireChallenges() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final AppPreferences[] received = new AppPreferences[1];
            LevelPlayPanel panel = new LevelPlayPanel(() -> { },
                    new ProgressStore(tempDir.resolve("progress.properties")), () -> { },
                    UserSession::guest,
                    AppPreferences.defaults(), next -> received[0] = next);

            // Applying externally pushed preferences must succeed without opening any dialog.
            AppPreferences next = new AppPreferences(WireStyle.BEZIER, false, false);
            panel.applyPreferences(next);

            assertFalse(LevelPlayPanel.allowsOnlineSchematics(LevelCategory.BASIC));
            assertFalse(LevelPlayPanel.allowsOnlineSchematics(LevelCategory.INTERMEDIATE));
            assertFalse(LevelPlayPanel.allowsOnlineSchematics(LevelCategory.COMBINATION));
            assertTrue(LevelPlayPanel.allowsOnlineSchematics(LevelCategory.CHALLENGES));
        });
    }

    private LevelPlayPanel newPanel() {
        return new LevelPlayPanel(() -> { },
                new ProgressStore(tempDir.resolve("progress.properties")), () -> { });
    }
}
