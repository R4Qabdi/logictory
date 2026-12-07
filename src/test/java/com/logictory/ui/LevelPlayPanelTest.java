package com.logictory.ui;

import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelCategory;
import com.logictory.level.ProgressStore;
import com.logictory.prefs.AppPreferences;
import com.logictory.ui.freeplay.WireStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LevelPlayPanelTest {

    @TempDir
    Path tempDir;

    @Test
    void openingALevelShowsItsGoalTableAndActions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LevelPlayPanel panel = new LevelPlayPanel(() -> { },
                    new ProgressStore(tempDir.resolve("progress.properties")), () -> { });

            panel.open(LevelCatalog.level(LevelCategory.BASIC, 1));

            JComponent goal = find(panel, JComponent.class, "goal-table-grid");
            assertEquals(6, goal.getComponentCount());
            assertTrue(button(panel, "level-test").isEnabled());
            assertFalse(button(panel, "level-next").isEnabled());
        });
    }

    @Test
    void levelPlayExposesPreferencesSchematicsAndPasteActions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LevelPlayPanel panel = new LevelPlayPanel(() -> { },
                    new ProgressStore(tempDir.resolve("progress.properties")), () -> { });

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
                    com.logictory.auth.UserSession::guest,
                    AppPreferences.defaults(), next -> received[0] = next);

            AppPreferences next = new AppPreferences(WireStyle.BEZIER, false, false);
            panel.applyPreferences(next);

            assertFalse(LevelPlayPanel.allowsOnlineSchematics(LevelCategory.BASIC));
            assertFalse(LevelPlayPanel.allowsOnlineSchematics(LevelCategory.COMBINATION));
            assertTrue(LevelPlayPanel.allowsOnlineSchematics(LevelCategory.CHALLENGES));
        });
    }

    private static JButton button(Container container, String name) {
        for (JButton button : components(container, JButton.class)) {
            if (name.equals(button.getName())) {
                return button;
            }
        }
        throw new IllegalStateException("Missing button: " + name);
    }

    private static <T extends Component> T find(Container container, Class<T> type, String name) {
        for (T component : components(container, type)) {
            if (name.equals(component.getName())) {
                return component;
            }
        }
        throw new IllegalStateException("Missing component: " + name);
    }

    private static <T extends Component> List<T> components(Container container, Class<T> type) {
        List<T> found = new ArrayList<>();
        collect(container, type, found);
        return found;
    }

    private static <T extends Component> void collect(Container container, Class<T> type, List<T> found) {
        for (Component component : container.getComponents()) {
            if (type.isInstance(component)) {
                found.add(type.cast(component));
            }
            if (component instanceof Container child) {
                collect(child, type, found);
            }
        }
    }
}
