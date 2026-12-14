package com.logictory.ui;

import com.logictory.auth.UserSession;
import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import com.logictory.level.Level;
import com.logictory.level.LevelBoard;
import com.logictory.level.LevelDraftStore;
import com.logictory.level.OnlineLevelStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.SwingUtilities;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static com.logictory.ui.SwingTestSupport.button;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verification and upload gating in {@link LevelEditorPanel}, on the EDT. */
class LevelEditorPanelTest {

    @TempDir
    Path tempDir;

    @Test
    void solvingTheLevelVerifiesItUntilARowChanges() throws Exception {
        AtomicReference<Level> tested = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            LevelEditorPanel editor = newEditor(UserSession.authenticated(7, "maker"),
                    (level, board) -> tested.set(level));
            editor.draft().setName("Copy A");
            editor.draft().setOutput(0, 0, false);
            editor.draft().setOutput(1, 0, false);
            editor.refreshStatus();
            assertFalse(editor.verified());
            assertFalse(button(editor, "editor-upload").isEnabled());

            button(editor, "editor-test").doClick();
            assertNotNull(tested.get());

            // Rows default to A=0,B=0 and A=0,B=1 with Y=0: an unwired output solves them.
            CircuitState solution = LevelBoard.startingState(tested.get());
            editor.markVerified(tested.get(), solution);
            assertTrue(editor.verified());
            assertTrue(button(editor, "editor-upload").isEnabled());

            editor.draft().setOutput(0, 0, true);
            editor.refreshStatus();
            assertFalse(editor.verified());
            assertFalse(button(editor, "editor-upload").isEnabled());
        });
    }

    @Test
    void staleSolutionsDoNotVerifyAnEditedDraft() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LevelEditorPanel editor = newEditor(UserSession.authenticated(7, "maker"), (level, board) -> { });
            editor.draft().setName("Stale");
            Level before = editor.draft().toLevel();
            editor.draft().addRow();

            Circuit circuit = new Circuit();
            circuit.restore(LevelBoard.startingState(before));
            Gate wire = circuit.addGate(GateType.OR, 300, 100);
            circuit.connect(1, wire.id(), 0);
            editor.markVerified(before, circuit.snapshot());

            assertFalse(editor.verified());
        });
    }

    @Test
    void gateRuleFieldsAndPresetsEditTheDraft() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LevelEditorPanel editor = newEditor(UserSession.guest(), (level, board) -> { });
            javax.swing.JTextField orField =
                    SwingTestSupport.find(editor, javax.swing.JTextField.class, "editor-limit-OR");
            orField.setText("2");
            assertEquals(2, editor.draft().gateLimits().limit(GateType.OR));
            orField.setText("0");
            assertEquals(0, editor.draft().gateLimits().limit(GateType.OR));
            orField.setText("x5y");
            assertEquals("5", orField.getText());
            orField.setText("");
            assertTrue(editor.draft().gateLimits().isEmpty());

            button(editor, "editor-limit-nand-only").doClick();
            assertTrue(editor.draft().gateLimits().allows(GateType.NAND));
            assertFalse(editor.draft().gateLimits().allows(GateType.OR));
            assertEquals("0", orField.getText());

            button(editor, "editor-limit-clear").doClick();
            assertTrue(editor.draft().gateLimits().isEmpty());
            assertEquals("", orField.getText());
        });
    }

    @Test
    void guestsAreAskedToSignInToUpload() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LevelEditorPanel editor = newEditor(UserSession.guest(), (level, board) -> { });
            assertEquals("Sign In to Upload", button(editor, "editor-upload").getText());
        });
    }

    private LevelEditorPanel newEditor(UserSession session,
                                       java.util.function.BiConsumer<Level, CircuitState> onTest) {
        return new LevelEditorPanel(() -> { }, () -> session, s -> { }, onTest,
                new LevelDraftStore(tempDir.resolve("levels")), new OnlineLevelStore());
    }
}
