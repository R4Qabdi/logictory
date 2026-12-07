package com.logictory.game;

/**
 * A directed connection from one gate's output to a specific input port of another gate.
 * Gates are referenced by id so wires stay valid across snapshots and restores.
 *
 * @param sourceId   id of the gate whose output drives the wire
 * @param targetId   id of the gate receiving the signal
 * @param targetPort zero-based input port index on the target gate
 */
public record Wire(int sourceId, int targetId, int targetPort) {

    /** Whether this wire feeds the given input port. */
    boolean feeds(int gateId, int port) {
        return targetId == gateId && targetPort == port;
    }

    /** Whether either end of this wire is attached to the given gate. */
    boolean touches(int gateId) {
        return sourceId == gateId || targetId == gateId;
    }
}
