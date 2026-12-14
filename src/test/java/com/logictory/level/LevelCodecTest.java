package com.logictory.level;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Round-tripping and validation of the custom level text format. */
class LevelCodecTest {

    @Test
    void roundTripsAPartialTableWithEscapedText() {
        Level level = new Level(LevelCategory.CUSTOM, 0, "Pipes | and \\ slashes",
                "Line one\nLine two", List.of("A", "B", "C", "D"), List.of("Y", "Z"),
                List.of(new GoalRow(0b1111, 0b01), new GoalRow(0b0000, 0b10), new GoalRow(0b1010, 0b11)));

        Level decoded = LevelCodec.decode(LevelCodec.encode(level));

        assertEquals(level.name(), decoded.name());
        assertEquals(level.description(), decoded.description());
        assertEquals(level.inputLabels(), decoded.inputLabels());
        assertEquals(level.outputLabels(), decoded.outputLabels());
        assertEquals(level.rows(), decoded.rows());
        assertEquals(3, decoded.rowCount());
        assertEquals(LevelCategory.CUSTOM, decoded.category());
    }

    @Test
    void rejectsBadData() {
        assertThrows(IllegalArgumentException.class, () -> LevelCodec.decode(null));
        assertThrows(IllegalArgumentException.class, () -> LevelCodec.decode("NOT-A-LEVEL\n"));
        assertThrows(IllegalArgumentException.class, () -> LevelCodec.decode(
                "LOGICTORY-LEVEL-1\nNAME|x\nIN|A\nOUT|Y\nROW|2|0\n"));
        assertThrows(IllegalArgumentException.class, () -> LevelCodec.decode(
                "LOGICTORY-LEVEL-1\nNAME|x\nIN|A|B|C|D|E|F|G|H|I\nOUT|Y\n"));
    }
}
