package com.logictory.level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unlock rules and on-disk persistence of {@link ProgressStore}. */
class ProgressStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void firstLevelsAreUnlockedAndEverythingElseIsLocked() {
        ProgressStore store = new ProgressStore(tempDir.resolve("progress.properties"));

        for (LevelCategory category : LevelCategory.campaign()) {
            assertTrue(store.isUnlocked(LevelCatalog.level(category, 1)));
            assertFalse(store.isUnlocked(LevelCatalog.level(category, 2)));
        }
    }

    @Test
    void clearingALevelUnlocksOnlyTheNextLevel() throws Exception {
        ProgressStore store = new ProgressStore(tempDir.resolve("progress.properties"));
        store.complete(LevelCatalog.level(LevelCategory.BASIC, 1));

        assertTrue(store.isCompleted(LevelCatalog.level(LevelCategory.BASIC, 1)));
        assertTrue(store.isUnlocked(LevelCatalog.level(LevelCategory.BASIC, 2)));
        assertFalse(store.isUnlocked(LevelCatalog.level(LevelCategory.BASIC, 3)));
        assertFalse(store.isUnlocked(LevelCatalog.level(LevelCategory.COMBINATION, 2)));
        assertEquals(1, store.completedCount(LevelCategory.BASIC));
        assertEquals(0, store.completedCount(LevelCategory.COMBINATION));
    }

    @Test
    void progressPersistsToDisk() throws Exception {
        Path file = tempDir.resolve("progress.properties");
        ProgressStore store = new ProgressStore(file);
        store.complete(LevelCatalog.level(LevelCategory.BASIC, 1));
        store.complete(LevelCatalog.level(LevelCategory.BASIC, 2));

        ProgressStore reloaded = new ProgressStore(file);
        assertTrue(reloaded.isCompleted(LevelCatalog.level(LevelCategory.BASIC, 1)));
        assertTrue(reloaded.isCompleted(LevelCatalog.level(LevelCategory.BASIC, 2)));
        assertTrue(reloaded.isUnlocked(LevelCatalog.level(LevelCategory.BASIC, 3)));
    }
}
