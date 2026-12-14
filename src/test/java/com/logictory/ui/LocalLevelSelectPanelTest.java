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
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.logictory.ui.SwingTestSupport.button;
import static com.logictory.ui.SwingTestSupport.components;
import static com.logictory.ui.SwingTestSupport.find;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for {@link LocalLevelSelectPanel}: tabs, lock state, preview and navigation, on the EDT. */
class LocalLevelSelectPanelTest {

    @TempDir
    Path tempDir;

    @Test
    void showsOneTabPerCategoryWithThirtyLevelsEach() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(newProgress());

            JTabbedPane tabs = find(panel, JTabbedPane.class, "category-tabs");
            assertEquals(4, tabs.getTabCount());
            assertEquals("Basic  0/30", tabs.getTitleAt(0));
            assertEquals("Intermediate  0/30", tabs.getTitleAt(1));
            assertEquals("Combination  0/30", tabs.getTitleAt(2));
            assertEquals("Challenges  0/30", tabs.getTitleAt(3));

            List<JButton> tiles = levelTiles(panel);
            assertEquals(120, tiles.size());
            assertEquals("level-BASIC.1", tiles.getFirst().getName());
        });
    }

    @Test
    void onlyTheFirstLevelStartsUnlocked() throws Exception {
        // "First" is per category: level 1 of every category is playable from the start.
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(newProgress());

            assertTrue(button(panel, "level-BASIC.1").isEnabled());
            assertFalse(button(panel, "level-BASIC.2").isEnabled());
            assertTrue(button(panel, "level-INTERMEDIATE.1").isEnabled());
            assertFalse(button(panel, "level-INTERMEDIATE.2").isEnabled());
            assertTrue(button(panel, "level-COMBINATION.1").isEnabled());
            assertTrue(button(panel, "level-CHALLENGES.1").isEnabled());
            assertFalse(button(panel, "level-COMBINATION.2").isEnabled());
            assertTrue(button(panel, "play-level").isEnabled());
            assertEquals("First Signal", panel.selectedLevelName());
        });
    }

    @Test
    void clearingALevelUnlocksTheNextOne() throws Exception {
        ProgressStore progress = newProgress();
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
    void previewShowsTheGoalTable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(newProgress());

            JComponent preview = find(panel, JComponent.class, "level-preview");
            assertNotNull(preview);
            assertFalse(namedComponents(preview, "goal-table").isEmpty());
            assertFalse(namedComponents(preview, "goal-table-grid").isEmpty());
            JLabel meta = find(preview, JLabel.class, "preview-meta");
            assertEquals("1 INPUT  /  1 OUTPUT", meta.getText());
        });
    }

    @Test
    void selectingCategoryTabSelectsItsNextLevel() throws Exception {
        ProgressStore progress = newProgress();
        SwingUtilities.invokeAndWait(() -> {
            LocalLevelSelectPanel panel = newPanel(progress);
            complete(progress, LevelCatalog.level(LevelCategory.BASIC, 1));
            panel.refreshProgress();

            // BASIC 1 is cleared, so the next level to play is BASIC 2.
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
                    () -> returnedToMenu.set(true), level -> { }, newProgress());
            button(panel, "level-select-back").doClick();
        });

        assertTrue(returnedToMenu.get());
    }

    private ProgressStore newProgress() {
        return new ProgressStore(tempDir.resolve("progress.properties"));
    }

    private static LocalLevelSelectPanel newPanel(ProgressStore progress) {
        return new LocalLevelSelectPanel(() -> { }, level -> { }, progress);
    }

    private static void complete(ProgressStore progress, Level level) {
        try {
            progress.complete(level);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Level tile buttons, which are named "level-CATEGORY.N". */
    private static List<JButton> levelTiles(JComponent container) {
        return components(container, JButton.class).stream()
                .filter(button -> button.getName() != null && button.getName().matches("level-[A-Z]+\\.[0-9]+"))
                .toList();
    }

    private static List<JComponent> namedComponents(JComponent container, String name) {
        return components(container, JComponent.class).stream()
                .filter(component -> name.equals(component.getName()))
                .toList();
    }
}
