package com.logictory.level;

import com.logictory.game.Circuit;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Gate limits: rules, codec round trip, checker enforcement and draft fingerprints. */
class GateLimitsTest {

    @Test
    void onlyForbidsEveryOtherPlayableGate() {
        GateLimits nandOnly = GateLimits.only(GateType.NAND);
        assertTrue(nandOnly.allows(GateType.NAND));
        assertNull(nandOnly.limit(GateType.NAND));
        assertFalse(nandOnly.allows(GateType.AND));
        assertEquals(0, nandOnly.limit(GateType.NOT));
        assertEquals(List.of("NAND only"), nandOnly.describe());
    }

    @Test
    void countsRemainingAndReportsViolations() {
        GateLimits limits = GateLimits.of(Map.of(GateType.OR, 2, GateType.XOR, 0));
        assertEquals(1, limits.remaining(GateType.OR, 1));
        assertEquals(0, limits.remaining(GateType.OR, 5));
        assertEquals(Integer.MAX_VALUE, limits.remaining(GateType.AND, 40));
        assertNull(limits.violation(Map.of(GateType.OR, 2, GateType.AND, 9)));
        assertTrue(limits.violation(Map.of(GateType.OR, 3)).contains("limit is 2"));
        assertTrue(limits.violation(Map.of(GateType.XOR, 1)).contains("not allowed"));
        assertEquals(List.of("OR: max 2", "XOR: not allowed"), limits.describe());
    }

    @Test
    void rejectsPinsAndOutOfRangeLimits() {
        assertThrows(IllegalArgumentException.class, () -> GateLimits.of(Map.of(GateType.INPUT, 1)));
        assertThrows(IllegalArgumentException.class, () -> GateLimits.of(Map.of(GateType.OR, -1)));
        assertThrows(IllegalArgumentException.class,
                () -> GateLimits.of(Map.of(GateType.OR, GateLimits.MAX_LIMIT + 1)));
    }

    @Test
    void codecRoundTripsLimitsAndReadsLevelsWithout() {
        Level level = new Level(LevelCategory.CUSTOM, 0, "Limited", "", List.of("A"), List.of("Y"),
                List.of(new GoalRow(0, 1), new GoalRow(1, 0)),
                GateLimits.of(Map.of(GateType.NAND, 1, GateType.NOT, 0)));
        Level decoded = LevelCodec.decode(LevelCodec.encode(level));
        assertEquals(level.gateLimits(), decoded.gateLimits());

        Level plain = LevelCodec.decode("LOGICTORY-LEVEL-1\nNAME|x\nIN|A\nOUT|Y\nROW|0|0\n");
        assertTrue(plain.gateLimits().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> LevelCodec.decode(
                "LOGICTORY-LEVEL-1\nNAME|x\nIN|A\nOUT|Y\nLIMIT|BOGUS|1\n"));
        assertThrows(IllegalArgumentException.class, () -> LevelCodec.decode(
                "LOGICTORY-LEVEL-1\nNAME|x\nIN|A\nOUT|Y\nLIMIT|INPUT|1\n"));
    }

    @Test
    void checkerRejectsBoardsThatBreakALimit() {
        // NOT built from a NAND with both inputs tied: valid under "NAND only", but a NOT gate is not.
        Level notLevel = new Level(LevelCategory.CUSTOM, 0, "Invert", "", List.of("A"), List.of("Y"),
                List.of(new GoalRow(0, 1), new GoalRow(1, 0)), GateLimits.only(GateType.NAND));

        Circuit withNot = new Circuit();
        Gate a = withNot.addGate(GateType.INPUT, 0, 0);
        Gate y = withNot.addGate(GateType.OUTPUT, 300, 0);
        Gate not = withNot.addGate(GateType.NOT, 150, 0);
        withNot.connect(a.id(), not.id(), 0);
        withNot.connect(not.id(), y.id(), 0);
        LevelChecker.Result rejected = LevelChecker.check(withNot, notLevel, List.of(a.id()), List.of(y.id()));
        assertFalse(rejected.solved());
        assertTrue(rejected.message().contains("NOT gates are not allowed"), rejected.message());

        Circuit withNand = new Circuit();
        Gate a2 = withNand.addGate(GateType.INPUT, 0, 0);
        Gate y2 = withNand.addGate(GateType.OUTPUT, 300, 0);
        Gate nand = withNand.addGate(GateType.NAND, 150, 0);
        withNand.connect(a2.id(), nand.id(), 0);
        withNand.connect(a2.id(), nand.id(), 1);
        withNand.connect(nand.id(), y2.id(), 0);
        LevelChecker.Result solved = LevelChecker.check(withNand, notLevel, List.of(a2.id()), List.of(y2.id()));
        assertTrue(solved.solved(), solved.message());
    }

    @Test
    void limitsAreCopiedByDraftsAndChangeTheFingerprint() {
        LevelDraft draft = new LevelDraft();
        draft.setName("Rules");
        draft.addRow();
        String before = draft.fingerprint();
        draft.setGateLimit(GateType.OR, 2);
        assertNotEquals(before, draft.fingerprint());
        assertEquals(2, draft.toLevel().gateLimits().limit(GateType.OR));

        LevelDraft copy = LevelDraft.of(draft.toLevel());
        assertEquals(draft.gateLimits(), copy.gateLimits());

        draft.setGateLimit(GateType.OR, null);
        assertEquals(before, draft.fingerprint());
    }
}
