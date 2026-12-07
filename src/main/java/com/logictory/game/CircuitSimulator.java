package com.logictory.game;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates the combinational circuit with a bounded fixed-point loop. Input gates keep
 * their user-set value; every other gate is recomputed from the wires feeding it.
 *
 * <p>Wires and gates are indexed once per simulation, so each pass is linear in the
 * number of gates rather than re-scanning the whole circuit for every input.</p>
 */
public final class CircuitSimulator {
    /** Lower bound for the id index's initial capacity. */
    private static final int MIN_INDEX_CAPACITY = 16;

    /**
     * Passes allowed on top of one per gate. An acyclic circuit settles within
     * (longest path + 1) passes, which never exceeds the gate count; the slack covers
     * the final "nothing changed" pass. Anything still changing after that is treated
     * as an oscillating feedback loop.
     */
    private static final int EXTRA_PASSES = 2;

    private CircuitSimulator() {
    }

    /**
     * Propagates signals until the circuit stops changing.
     *
     * @return true when the circuit settled, false when it hit the pass limit
     *         (typically an oscillating feedback loop).
     */
    public static boolean simulate(Circuit circuit) {
        List<Gate> gates = circuit.gates();
        Map<Integer, Gate> gatesById = indexById(gates);
        Map<Integer, Wire[]> incomingByTarget = indexIncomingWires(circuit.wires(), gatesById);

        int maxPasses = gates.size() + EXTRA_PASSES;
        for (int pass = 0; pass < maxPasses; pass++) {
            boolean changed = false;
            for (Gate gate : gates) {
                if (gate.type() != GateType.INPUT) {
                    changed |= update(gate, incomingByTarget.get(gate.id()), gatesById);
                }
            }
            if (!changed) {
                return true;
            }
        }
        return false;
    }

    private static Map<Integer, Gate> indexById(List<Gate> gates) {
        Map<Integer, Gate> gatesById = new HashMap<>(Math.max(MIN_INDEX_CAPACITY, gates.size() * 2));
        for (Gate gate : gates) {
            gatesById.put(gate.id(), gate);
        }
        return gatesById;
    }

    /**
     * Maps each target gate id to an array indexed by input port holding the wire that
     * feeds it. Wires to unknown gates or out-of-range ports are ignored.
     */
    private static Map<Integer, Wire[]> indexIncomingWires(List<Wire> wires, Map<Integer, Gate> gatesById) {
        Map<Integer, Wire[]> incomingByTarget = new HashMap<>();
        for (Wire wire : wires) {
            Gate target = gatesById.get(wire.targetId());
            if (target == null) {
                continue;
            }
            int inputCount = target.type().inputCount();
            int port = wire.targetPort();
            if (port < 0 || port >= inputCount) {
                continue;
            }
            incomingByTarget.computeIfAbsent(wire.targetId(), id -> new Wire[inputCount])[port] = wire;
        }
        return incomingByTarget;
    }

    /**
     * Reads the gate's inputs from its source gates (unconnected inputs read as false),
     * then recomputes its output.
     *
     * @param incoming the wires per input port, or {@code null} if nothing is connected
     * @return whether the output changed
     */
    private static boolean update(Gate gate, Wire[] incoming, Map<Integer, Gate> gatesById) {
        int inputCount = gate.type().inputCount();
        for (int port = 0; port < inputCount; port++) {
            Wire wire = incoming == null ? null : incoming[port];
            Gate source = wire == null ? null : gatesById.get(wire.sourceId());
            gate.setInput(port, source != null && source.output());
        }
        boolean value = evaluate(gate);
        if (gate.output() == value) {
            return false;
        }
        gate.setOutput(value);
        return true;
    }

    /** The gate's logic function applied to its current inputs. */
    private static boolean evaluate(Gate gate) {
        return switch (gate.type()) {
            case AND -> gate.input(0) & gate.input(1);
            case OR -> gate.input(0) | gate.input(1);
            case NOT -> !gate.input(0);
            case NAND -> !(gate.input(0) & gate.input(1));
            case NOR -> !(gate.input(0) | gate.input(1));
            case XOR -> gate.input(0) ^ gate.input(1);
            case XNOR -> !(gate.input(0) ^ gate.input(1));
            case OUTPUT -> gate.input(0);
            // Inputs are never evaluated (they keep the user-set value); listed for exhaustiveness.
            case INPUT -> false;
        };
    }
}
