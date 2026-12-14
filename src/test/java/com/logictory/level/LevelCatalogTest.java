package com.logictory.level;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Structure of the built-in campaign and correctness of the generated truth tables. */
class LevelCatalogTest {

    @Test
    void hasThirtySequentialLevelsInEachCategory() {
        for (LevelCategory category : LevelCategory.campaign()) {
            List<Level> levels = LevelCatalog.levels(category);
            assertEquals(30, levels.size());
            for (int i = 0; i < levels.size(); i++) {
                assertEquals(i + 1, levels.get(i).number());
                assertEquals(category, levels.get(i).category());
            }
        }
        assertEquals(120, LevelCatalog.all().size());
    }

    @Test
    void levelNamesAreUniqueWithinEachCategory() {
        for (LevelCategory category : LevelCategory.campaign()) {
            Set<String> names = new HashSet<>();
            for (Level level : LevelCatalog.levels(category)) {
                assertTrue(names.add(level.name()), "Duplicate level name: " + level.name());
            }
        }
    }

    @Test
    void andGateTruthTableIsCorrect() {
        Level and = LevelCatalog.level(LevelCategory.BASIC, 3);
        assertEquals(2, and.inputCount());
        assertEquals(1, and.outputCount());
        assertEquals(4, and.rowCount());
        assertFalse(and.outputValue(0, 0));
        assertFalse(and.outputValue(1, 0));
        assertFalse(and.outputValue(2, 0));
        assertTrue(and.outputValue(3, 0));
    }

    @Test
    void fullAdderTruthTablePacksBothOutputs() {
        Level adder = LevelCatalog.level(LevelCategory.COMBINATION, 5);
        assertEquals(List.of("A", "B", "C"), adder.inputLabels());
        assertEquals(List.of("Sum", "Cout"), adder.outputLabels());
        assertEquals(8, adder.rowCount());

        // Row 001: Sum=1, Cout=0.
        assertTrue(adder.outputValue(1, 0));
        assertFalse(adder.outputValue(1, 1));
        // Row 011: Sum=0, Cout=1.
        assertFalse(adder.outputValue(3, 0));
        assertTrue(adder.outputValue(3, 1));
        // Row 111: Sum=1, Cout=1.
        assertTrue(adder.outputValue(7, 0));
        assertTrue(adder.outputValue(7, 1));
    }

    @Test
    void nextReturnsNullAtTheEndOfACategory() {
        Level last = LevelCatalog.level(LevelCategory.BASIC, 30);
        assertNull(LevelCatalog.next(last));
        assertEquals(2, LevelCatalog.next(LevelCatalog.level(LevelCategory.BASIC, 1)).number());
        assertThrows(IllegalArgumentException.class, () -> LevelCatalog.level(LevelCategory.BASIC, 31));
    }
}
