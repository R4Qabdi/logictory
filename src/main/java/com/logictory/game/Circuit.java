package com.logictory.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The mutable model of a board: a set of gates plus the wires between them.
 *
 * <p>The order of {@link #gates()} doubles as the paint order (last is drawn on top),
 * which is why {@link #bringToFront} reorders the list. Gate ids come from an
 * increasing counter, so removed ids are not reused while wires or snapshots might
 * still refer to them.</p>
 */
public final class Circuit {
    /** Id handed to the first gate of an empty circuit. */
    private static final int FIRST_GATE_ID = 1;

    private final List<Gate> gates = new ArrayList<>();
    private final Map<Integer, Gate> gatesById = new HashMap<>();
    private final List<Wire> wires = new ArrayList<>();
    private int nextId = FIRST_GATE_ID;

    /** Creates a gate with a fresh id at the given board position and adds it on top. */
    public Gate addGate(GateType type, int x, int y) {
        Gate gate = new Gate(nextId++, type, x, y);
        register(gate);
        return gate;
    }

    /** All gates in paint order (bottom first); the returned list is read-only. */
    public List<Gate> gates() {
        return Collections.unmodifiableList(gates);
    }

    /** All wires; the returned list is read-only. */
    public List<Wire> wires() {
        return Collections.unmodifiableList(wires);
    }

    /** Looks up a gate by id, or returns {@code null} if no such gate exists. */
    public Gate gate(int id) {
        return gatesById.get(id);
    }

    /** Moves a gate to the end of the paint order so it is drawn above the others. */
    public void bringToFront(Gate gate) {
        if (gates.remove(gate)) {
            gates.add(gate);
        }
    }

    /** Removes a gate together with every wire attached to it. */
    public void removeGate(Gate gate) {
        gates.remove(gate);
        gatesById.remove(gate.id());
        wires.removeIf(wire -> wire.touches(gate.id()));
    }

    /**
     * Connects an output to an input. Each input accepts a single wire; connecting again
     * replaces the previous wire. Returns false when the connection is not allowed.
     */
    public boolean connect(int sourceId, int targetId, int targetPort) {
        if (!canConnect(sourceId, targetId, targetPort)) {
            return false;
        }
        wires.removeIf(wire -> wire.feeds(targetId, targetPort));
        wires.add(new Wire(sourceId, targetId, targetPort));
        return true;
    }

    /** Removes a single wire; does nothing if it is not part of this circuit. */
    public void disconnect(Wire wire) {
        wires.remove(wire);
    }

    /** Returns the wire feeding the given input port, or {@code null} if it is unconnected. */
    public Wire wireInto(int targetId, int targetPort) {
        for (Wire wire : wires) {
            if (wire.feeds(targetId, targetPort)) {
                return wire;
            }
        }
        return null;
    }

    /** Removes everything and restarts id allocation from the beginning. */
    public void clear() {
        clearContents();
        nextId = FIRST_GATE_ID;
    }

    /** Captures the complete editable state of this circuit. */
    public CircuitState snapshot() {
        List<CircuitState.GateState> gateStates = new ArrayList<>(gates.size());
        for (Gate gate : gates) {
            gateStates.add(new CircuitState.GateState(
                    gate.id(), gate.type(), gate.x(), gate.y(), gate.output()));
        }
        return new CircuitState(gateStates, wires, nextId);
    }

    /** Replaces the circuit with a previously captured snapshot. */
    public void restore(CircuitState state) {
        clearContents();
        for (CircuitState.GateState gateState : state.gates()) {
            Gate gate = new Gate(gateState.id(), gateState.type(), gateState.x(), gateState.y());
            gate.setOutput(gateState.output());
            register(gate);
        }
        wires.addAll(state.wires());
        nextId = state.nextId();
    }

    /**
     * A wire must join two distinct existing gates, start at a gate that has an output
     * and end at a valid input port of the target.
     */
    private boolean canConnect(int sourceId, int targetId, int targetPort) {
        Gate source = gate(sourceId);
        Gate target = gate(targetId);
        if (source == null || target == null || sourceId == targetId) {
            return false;
        }
        if (source.type().outputCount() == 0) {
            return false;
        }
        return targetPort >= 0 && targetPort < target.type().inputCount();
    }

    /** Adds a gate to both the paint-order list and the id index. */
    private void register(Gate gate) {
        gates.add(gate);
        gatesById.put(gate.id(), gate);
    }

    /** Empties gates and wires without touching the id counter. */
    private void clearContents() {
        gates.clear();
        gatesById.clear();
        wires.clear();
    }
}
