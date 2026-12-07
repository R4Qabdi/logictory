package com.logictory.game;

import java.util.List;

/**
 * Immutable snapshot of a circuit, used for undo/redo history and the clipboard.
 * Wires refer to gate ids, so gate ids and the next id counter are preserved.
 *
 * @param gates  every gate in paint order
 * @param wires  every wire
 * @param nextId the id the circuit will assign to its next new gate
 */
public record CircuitState(List<GateState> gates, List<Wire> wires, int nextId) {
    /** Defensively copies both lists so later edits to the source circuit cannot leak in. */
    public CircuitState {
        gates = List.copyOf(gates);
        wires = List.copyOf(wires);
    }

    /**
     * The parts of a gate that are not derived from the simulation. The output is kept
     * because input gates hold a user-set value that cannot be recomputed.
     */
    public record GateState(int id, GateType type, int x, int y, boolean output) {
    }
}
