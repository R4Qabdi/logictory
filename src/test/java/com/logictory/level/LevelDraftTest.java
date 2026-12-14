package com.logictory.level;

import com.logictory.game.Circuit;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Editing, validation and persistence of level-editor drafts. */
class LevelDraftTest {

    @TempDir
    Path tempDir;

    @Test
    void rowCountIsIndependentOfTheInputCount() {
        LevelDraft draft = named("Few rows");
        draft.setInputCount(4);
        draft.setOutputCount(3);
        draft.addRow();
        draft.addRow();
        draft.addRow();

        assertEquals(3, draft.rowCount());
        assertTrue(draft.validate().isEmpty(), draft.validate().toString());
        assertEquals(3, draft.toLevel().rowCount());
    }

    @Test
    void validationReportsMissingNameRowsLabelsAndDuplicates() {
        LevelDraft draft = new LevelDraft();
        assertTrue(draft.validate().contains("Give the level a name."));
        assertTrue(draft.validate().contains("Add at least one goal row."));

        draft.setName("Dupes");
        draft.addRow();
        draft.addRow();
        draft.setInput(1, 0, false);
        draft.setInput(1, 1, false);
        assertEquals(List.of(1), List.copyOf(draft.duplicateRows()));
        assertTrue(draft.validate().getFirst().contains("repeats"), draft.validate().toString());

        draft.setInput(1, 1, true);
        draft.setOutputLabel(0, "A");
        assertTrue(draft.validate().getFirst().contains("used twice"), draft.validate().toString());

        draft.setOutputLabel(0, "bad label");
        assertTrue(draft.validate().getFirst().contains("letters"), draft.validate().toString());
    }

    @Test
    void resizingKeepsRowsAndClampsToEightPins() {
        LevelDraft draft = named("Resize");
        draft.addRow();
        draft.setInput(0, 0, true);
        draft.setOutput(0, 0, true);

        draft.setInputCount(3);
        assertTrue(draft.input(0, 0));
        assertFalse(draft.input(0, 2));

        draft.setInputCount(1);
        assertTrue(draft.input(0, 0));

        draft.setOutputCount(20);
        assertEquals(Level.MAX_PINS, draft.outputCount());
        assertTrue(draft.output(0, 0));
        draft.setInputCount(0);
        assertEquals(1, draft.inputCount());
    }

    @Test
    void fillMissingRowsAppendsOnlyUnlistedCombinations() {
        LevelDraft draft = named("Fill");
        draft.setInputCount(3);
        draft.addRow();
        draft.setInput(0, 0, true);

        draft.fillMissingRows();

        assertEquals(8, draft.rowCount());
        assertTrue(draft.duplicateRows().isEmpty());
        assertTrue(draft.input(0, 0));
    }

    @Test
    void fingerprintIgnoresNameButTracksRows() {
        LevelDraft draft = named("Print");
        draft.addRow();
        String before = draft.fingerprint();

        draft.setName("Renamed");
        draft.setDescription("New text");
        assertEquals(before, draft.fingerprint());

        draft.setOutput(0, 0, true);
        assertNotEquals(before, draft.fingerprint());
    }

    @Test
    void boardSolutionIsRecheckedAgainstTheLevel() {
        LevelDraft draft = named("And-ish");
        draft.addRow();
        draft.setInput(0, 0, true);
        draft.setInput(0, 1, true);
        draft.setOutput(0, 0, true);
        Level level = draft.toLevel();

        Circuit circuit = new Circuit();
        circuit.restore(LevelBoard.startingState(level));
        Gate and = circuit.addGate(GateType.AND, 300, 100);
        circuit.connect(1, and.id(), 0);
        circuit.connect(2, and.id(), 1);
        circuit.connect(and.id(), 3, 0);

        assertTrue(LevelBoard.solves(level, circuit.snapshot()));
        assertFalse(LevelBoard.solves(level, LevelBoard.startingState(level)));
        assertFalse(LevelBoard.solves(level, null));
    }

    @Test
    void draftsSaveListAndLoad() throws Exception {
        LevelDraftStore store = new LevelDraftStore(tempDir.resolve("levels"));
        LevelDraft draft = named("Saved Level");
        draft.addRow();
        store.save(draft.toLevel());

        List<LevelDraftStore.DraftFile> drafts = store.list();
        assertEquals(1, drafts.size());
        assertEquals("Saved Level", drafts.getFirst().name());
        assertEquals(draft.toLevel().rows(), store.load(drafts.getFirst()).rows());

        store.delete(drafts.getFirst());
        assertTrue(store.list().isEmpty());
    }

    private static LevelDraft named(String name) {
        LevelDraft draft = new LevelDraft();
        draft.setName(name);
        return draft;
    }
}
