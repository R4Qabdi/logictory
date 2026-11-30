package com.logictory.ui;

import com.logictory.level.Level;
import com.logictory.level.LevelCatalog;
import com.logictory.level.LevelCategory;
import com.logictory.level.ProgressStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalLevelSelectPanelTest {

    @TempDir
    Path tempDir;

    @Test
    void showsOneTabPerCategoryWithThirtyLevelsEach() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(new ProgressStore(tempDir.resolve("progress.properties")));

            JTabbedPane tabs = find(panel, JTabbedPane.class, "category-tabs");
            assertEquals(3, tabs.getTabCount());
            assertEquals("Basic  0/30", tabs.getTitleAt(0));
            assertEquals("Combination  0/30", tabs.getTitleAt(1));
            assertEquals("Challenges  0/30", tabs.getTitleAt(2));

            List<JButton> tiles = levelTiles(panel);
            assertEquals(90, tiles.size());
            assertEquals("level-BASIC.1", tiles.getFirst().getName());
        });
    }

    @Test
    void onlyTheFirstLevelStartsUnlocked() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(new ProgressStore(tempDir.resolve("progress.properties")));

            assertTrue(button(panel, "level-BASIC.1").isEnabled());
            assertFalse(button(panel, "level-BASIC.2").isEnabled());
            assertTrue(button(panel, "level-COMBINATION.1").isEnabled());
            assertTrue(button(panel, "level-CHALLENGES.1").isEnabled());
            assertFalse(button(panel, "level-COMBINATION.2").isEnabled());
            assertTrue(button(panel, "play-level").isEnabled());
            assertEquals("First Signal", panel.selectedLevelName());
        });
    }

    @Test
    void clearingALevelUnlocksTheNextOne() throws Exception {
        ProgressStore progress = new ProgressStore(tempDir.resolve("progress.properties"));
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(progress);
            complete(progress, LevelCatalog.level(LevelCategory.BASIC, 1));
            panel.refreshProgress();

            assertTrue(button(panel, "level-BASIC.2").isEnabled());
            assertFalse(button(panel, "level-BASIC.3").isEnabled());
            JTabbedPane tabs = find(panel, JTabbedPane.class, "category-tabs");
            assertEquals("Basic  1/30", tabs.getTitleAt(0));
        });
    }

    @Test
    void previewDoesNotRevealAGoalTable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(new ProgressStore(tempDir.resolve("progress.properties")));

            JComponent preview = find(panel, JComponent.class, "level-preview");
            assertNotNull(preview);
            assertTrue(namedComponents(preview, "goal-table").isEmpty());
            assertTrue(namedComponents(preview, "truth-table").isEmpty());
            JLabel meta = find(preview, JLabel.class, "preview-meta");
            assertEquals("1 INPUT  /  1 OUTPUT", meta.getText());
        });
    }

    @Test
    void selectingCategoryTabSelectsItsNextLevel() throws Exception {
        ProgressStore progress = new ProgressStore(tempDir.resolve("progress.properties"));
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(progress);
            complete(progress, LevelCatalog.level(LevelCategory.BASIC, 1));
            panel.refreshProgress();

            panel.selectCategory(LevelCategory.BASIC);
            assertEquals("Inverter", panel.selectedLevelName());

            panel.selectCategory(LevelCategory.COMBINATION);
            assertTrue(button(panel, "level-COMBINATION.1").isEnabled());
            assertEquals("2:1 Multiplexer", panel.selectedLevelName());
        });
    }

    @Test
    void backButtonInvokesNavigationCallback() throws Exception {
        AtomicBoolean returnedToMenu = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = new LocalLevelSelectPanel(
                    () -> returnedToMenu.set(true), level -> { },
                    new ProgressStore(tempDir.resolve("progress.properties")));
            button(panel, "level-select-back").doClick();
        });

        assertTrue(returnedToMenu.get());
    }

    private LocalLevelSelectPanel newPanel(ProgressStore progress) {
        return new LocalLevelSelectPanel(() -> { }, level -> { }, progress);
    }

    private static void complete(ProgressStore progress, Level level) {
        try {
            progress.complete(level);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static List<JButton> levelTiles(Container container) {
        List<JButton> found = new ArrayList<>();
        for (JButton button : components(container, JButton.class)) {
            if (button.getName() != null && button.getName().matches("level-[A-Z]+\\.[0-9]+")) {
                found.add(button);
            }
        }
        return found;
    }

    private static JButton button(Container container, String name) {
        return find(container, JButton.class, name);
    }

    private static <T extends Component> T find(Container container, Class<T> type, String name) {
        for (T component : components(container, type)) {
            if (name.equals(component.getName())) {
                return component;
            }
        }
        throw new IllegalStateException("Missing component: " + name);
    }

    private static List<JComponent> namedComponents(Container container, String name) {
        List<JComponent> found = new ArrayList<>();
        for (JComponent component : components(container, JComponent.class)) {
            if (name.equals(component.getName())) {
                found.add(component);
            }
        }
        return found;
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
