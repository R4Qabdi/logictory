package com.logictory.schematic;

import com.logictory.game.CircuitState;
import com.logictory.game.GateType;
import com.logictory.game.Wire;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Compact, dependency-free text format for circuit snapshots. It is stored in the
 * database TEXT columns and in local schematic files.
 *
 * <p>Format: a version header line followed by one record per line, fields separated
 * by {@code |}:</p>
 * <pre>
 * LOGICTORY-SCHEMATIC-1
 * G|id|TYPE|x|y|output     one per gate, TYPE is a GateType name, output is 0 or 1
 * W|sourceId|targetId|port one per wire
 * N|nextId                 the circuit's next free gate id
 * </pre>
 * <p>Blank lines are ignored. Decoding is strict about structure but forgiving about
 * {@code nextId}, which is raised past the highest gate id if needed.</p>
 */
public final class SchematicCodec {
    private static final String HEADER = "LOGICTORY-SCHEMATIC-1";

    private static final String GATE = "G";
    private static final String WIRE = "W";
    private static final String NEXT_ID = "N";
    private static final char SEPARATOR = '|';

    /** Field counts per record type, including the leading tag. */
    private static final int GATE_FIELDS = 6;
    private static final int WIRE_FIELDS = 4;
    private static final int NEXT_ID_FIELDS = 2;

    private SchematicCodec() {
    }

    /** Serialises a snapshot; the result always ends with a newline. */
    public static String encode(CircuitState state) {
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        for (CircuitState.GateState gate : state.gates()) {
            appendRecord(out, GATE, gate.id(), gate.type().name(), gate.x(), gate.y(), gate.output() ? '1' : '0');
        }
        for (Wire wire : state.wires()) {
            appendRecord(out, WIRE, wire.sourceId(), wire.targetId(), wire.targetPort());
        }
        appendRecord(out, NEXT_ID, state.nextId());
        return out.toString();
    }

    /**
     * Parses text produced by {@link #encode}.
     *
     * @throws IllegalArgumentException if the data is missing, has the wrong header, is
     *                                  malformed, or has wires referring to unknown gates
     */
    public static CircuitState decode(String data) {
        if (data == null) {
            throw new IllegalArgumentException("Missing schematic data.");
        }
        String[] lines = data.split("\\R");
        if (lines.length == 0 || !HEADER.equals(lines[0].trim())) {
            throw new IllegalArgumentException("Unrecognized schematic format.");
        }

        Decoder decoder = new Decoder();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (!line.isEmpty()) {
                decoder.readRecord(line);
            }
        }
        return decoder.build();
    }

    private static void appendRecord(StringBuilder out, String tag, Object... fields) {
        out.append(tag);
        for (Object field : fields) {
            out.append(SEPARATOR).append(field);
        }
        out.append('\n');
    }

    /** Accumulates records while decoding, then validates and assembles the snapshot. */
    private static final class Decoder {
        private final List<CircuitState.GateState> gates = new ArrayList<>();
        private final List<Wire> wires = new ArrayList<>();
        private final Set<Integer> gateIds = new HashSet<>();
        private int nextId = 0;
        private int maxGateId = 0;

        void readRecord(String line) {
            // Limit -1 keeps trailing empty fields so field-count checks catch them.
            String[] parts = line.split("\\|", -1);
            try {
                switch (parts[0]) {
                    case GATE -> readGate(parts);
                    case WIRE -> readWire(parts);
                    case NEXT_ID -> readNextId(parts);
                    default -> throw new IllegalArgumentException("Unknown schematic entry: " + parts[0]);
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid number in schematic data.", e);
            }
        }

        private void readGate(String[] parts) {
            requireFields(parts, GATE_FIELDS, "Malformed gate entry.");
            int id = Integer.parseInt(parts[1]);
            if (!gateIds.add(id)) {
                throw new IllegalArgumentException("Duplicate gate id " + id + ".");
            }
            gates.add(new CircuitState.GateState(
                    id,
                    GateType.valueOf(parts[2]),
                    Integer.parseInt(parts[3]),
                    Integer.parseInt(parts[4]),
                    "1".equals(parts[5])));
            maxGateId = Math.max(maxGateId, id);
        }

        private void readWire(String[] parts) {
            requireFields(parts, WIRE_FIELDS, "Malformed wire entry.");
            wires.add(new Wire(
                    Integer.parseInt(parts[1]),
                    Integer.parseInt(parts[2]),
                    Integer.parseInt(parts[3])));
        }

        private void readNextId(String[] parts) {
            requireFields(parts, NEXT_ID_FIELDS, "Malformed next-id entry.");
            nextId = Integer.parseInt(parts[1]);
        }

        private static void requireFields(String[] parts, int expected, String message) {
            if (parts.length != expected) {
                throw new IllegalArgumentException(message);
            }
        }

        /**
         * Checks wire endpoints (gates and wires may appear in any order, so this waits
         * until everything is read) and makes sure new gates cannot collide with
         * existing ids.
         */
        CircuitState build() {
            for (Wire wire : wires) {
                if (!gateIds.contains(wire.sourceId()) || !gateIds.contains(wire.targetId())) {
                    throw new IllegalArgumentException("Wire references a missing gate.");
                }
            }
            return new CircuitState(gates, wires, Math.max(1, Math.max(nextId, maxGateId + 1)));
        }
    }
}
