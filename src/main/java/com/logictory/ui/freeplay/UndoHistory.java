package com.logictory.ui.freeplay;

import com.logictory.game.Circuit;
import com.logictory.game.CircuitState;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Snapshot-based undo/redo history for one {@link Circuit}.
 *
 * <p>Every undo entry is a full {@link CircuitState} of the board <em>before</em> an edit.
 * An edit is bracketed by {@link #begin()} and {@link #commit()}: {@code begin} captures the
 * "before" snapshot (only once, so nested or repeated calls during one gesture are harmless)
 * and {@code commit} pushes it if the board actually changed. A gesture that is abandoned
 * can either be {@linkplain #discardPending() forgotten} or {@linkplain #revertPending()
 * rolled back}.
 *
 * <p>The history is capped at {@link #MAX_HISTORY} entries; the oldest are dropped first.
 * Any new commit clears the redo stack.
 */
final class UndoHistory {
    /** Maximum number of undo steps kept. */
    static final int MAX_HISTORY = 100;

    private final Circuit circuit;
    /** Most recent "before" snapshot on top. */
    private final Deque<CircuitState> undoStack = new ArrayDeque<>();
    /** States undone most recently on top. */
    private final Deque<CircuitState> redoStack = new ArrayDeque<>();
    /** Snapshot taken by {@link #begin()} for the edit currently in progress, or {@code null}. */
    private CircuitState pending;

    UndoHistory(Circuit circuit) {
        this.circuit = circuit;
    }

    /** Returns whether there is at least one step to undo. */
    boolean canUndo() {
        return !undoStack.isEmpty();
    }

    /** Returns whether there is at least one step to redo. */
    boolean canRedo() {
        return !redoStack.isEmpty();
    }

    /** Captures the current board as the "before" state of an edit, unless one is already pending. */
    void begin() {
        if (pending == null) {
            pending = circuit.snapshot();
        }
    }

    /**
     * Finishes the pending edit. The "before" snapshot is recorded only if the board now differs
     * from it, so no-op gestures (a click without a drag, say) do not create empty undo steps.
     *
     * @return {@code true} if a new undo step was recorded
     */
    boolean commit() {
        if (pending == null) {
            return false;
        }
        CircuitState before = pending;
        pending = null;
        if (before.equals(circuit.snapshot())) {
            return false;
        }
        undoStack.push(before);
        while (undoStack.size() > MAX_HISTORY) {
            undoStack.removeLast();
        }
        redoStack.clear();
        return true;
    }

    /** Forgets the pending edit without touching the board. */
    void discardPending() {
        pending = null;
    }

    /**
     * Restores the board to the pending "before" snapshot (for example when a drag is
     * cancelled with Escape) and forgets it.
     *
     * @return {@code true} if the board was actually changed and needs to be refreshed
     */
    boolean revertPending() {
        if (pending == null) {
            return false;
        }
        CircuitState before = pending;
        pending = null;
        if (before.equals(circuit.snapshot())) {
            return false;
        }
        circuit.restore(before);
        return true;
    }

    /**
     * Steps back one edit. The current board is pushed onto the redo stack; the caller is
     * responsible for applying the returned state to the board.
     *
     * @return the state to restore, or {@code null} if there is nothing to undo
     */
    CircuitState undo() {
        return step(undoStack, redoStack);
    }

    /**
     * Steps forward one undone edit. Mirror image of {@link #undo()}.
     *
     * @return the state to restore, or {@code null} if there is nothing to redo
     */
    CircuitState redo() {
        return step(redoStack, undoStack);
    }

    /** Forgets every undo and redo step, e.g. when a level starts so undo cannot reach a previous board. */
    void clear() {
        undoStack.clear();
        redoStack.clear();
        pending = null;
    }

    private CircuitState step(Deque<CircuitState> from, Deque<CircuitState> to) {
        if (from.isEmpty()) {
            return null;
        }
        pending = null;
        to.push(circuit.snapshot());
        return from.pop();
    }
}
