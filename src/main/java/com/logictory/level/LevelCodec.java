package com.logictory.level;

import com.logictory.game.GateType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Text format for custom levels, used for local drafts and the online catalog.
 *
 * <pre>
 * LOGICTORY-LEVEL-1
 * NAME|escaped name
 * DESC|escaped description
 * IN|A|B|C           input labels, in column order
 * OUT|Y|Z            output labels, in column order
 * ROW|inputMask|outputBits   one per goal row, in display order
 * LIMIT|NAND|2       optional, one per limited gate type (0 = not allowed)
 * </pre>
 * <p>In NAME and DESC, backslash, pipe and newline are escaped as {@code \\}, {@code \p}
 * and {@code \n}. Labels never contain those characters (see {@link LevelDraft}).</p>
 */
public final class LevelCodec {
    private static final String HEADER = "LOGICTORY-LEVEL-1";

    private LevelCodec() {
    }

    /** Serialises a level's goal definition; category and number are not stored. */
    public static String encode(Level level) {
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        out.append("NAME|").append(escape(level.name())).append('\n');
        out.append("DESC|").append(escape(level.description())).append('\n');
        out.append("IN");
        level.inputLabels().forEach(label -> out.append('|').append(label));
        out.append("\nOUT");
        level.outputLabels().forEach(label -> out.append('|').append(label));
        out.append('\n');
        for (GoalRow row : level.rows()) {
            out.append("ROW|").append(row.inputMask()).append('|').append(row.outputBits()).append('\n');
        }
        for (GateType type : GateLimits.PLAYABLE) {
            Integer max = level.gateLimits().limit(type);
            if (max != null) {
                out.append("LIMIT|").append(type.name()).append('|').append(max).append('\n');
            }
        }
        return out.toString();
    }

    /**
     * Parses text produced by {@link #encode} into a {@link LevelCategory#CUSTOM} level.
     *
     * @throws IllegalArgumentException if the text is malformed or out of range
     */
    public static Level decode(String data) {
        if (data == null) {
            throw new IllegalArgumentException("Missing level data.");
        }
        String[] lines = data.split("\\R");
        if (lines.length == 0 || !HEADER.equals(lines[0].trim())) {
            throw new IllegalArgumentException("Unrecognized level format.");
        }
        String name = null;
        String description = "";
        List<String> inputs = null;
        List<String> outputs = null;
        List<GoalRow> rows = new ArrayList<>();
        Map<GateType, Integer> limits = new EnumMap<>(GateType.class);
        try {
            for (int i = 1; i < lines.length; i++) {
                String line = lines[i];
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split("\\|", -1);
                switch (parts[0]) {
                    case "NAME" -> name = unescape(rest(line));
                    case "DESC" -> description = unescape(rest(line));
                    case "IN" -> inputs = labels(parts);
                    case "OUT" -> outputs = labels(parts);
                    case "ROW" -> {
                        if (parts.length != 3) {
                            throw new IllegalArgumentException("Malformed goal row.");
                        }
                        rows.add(new GoalRow(Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
                    }
                    case "LIMIT" -> {
                        if (parts.length != 3) {
                            throw new IllegalArgumentException("Malformed gate limit.");
                        }
                        limits.put(gateType(parts[1]), Integer.parseInt(parts[2]));
                    }
                    default -> throw new IllegalArgumentException("Unknown level entry: " + parts[0]);
                }
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid number in level data.", e);
        }
        if (name == null || inputs == null || outputs == null) {
            throw new IllegalArgumentException("Level data is incomplete.");
        }
        checkRange(inputs.size(), "inputs");
        checkRange(outputs.size(), "outputs");
        int inputLimit = 1 << inputs.size();
        int outputLimit = 1 << outputs.size();
        for (GoalRow row : rows) {
            if (row.inputMask() < 0 || row.inputMask() >= inputLimit
                    || row.outputBits() < 0 || row.outputBits() >= outputLimit) {
                throw new IllegalArgumentException("Goal row out of range.");
            }
        }
        return new Level(LevelCategory.CUSTOM, 0, name, description, inputs, outputs, rows,
                GateLimits.of(limits));
    }

    private static GateType gateType(String name) {
        try {
            return GateType.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown gate type: " + name, e);
        }
    }

    private static void checkRange(int count, String what) {
        if (count < 1 || count > Level.MAX_PINS) {
            throw new IllegalArgumentException("A level needs 1 to " + Level.MAX_PINS + " " + what + ".");
        }
    }

    private static List<String> labels(String[] parts) {
        List<String> labels = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            labels.add(parts[i]);
        }
        return labels;
    }

    /** Everything after the first separator. */
    private static String rest(String line) {
        int index = line.indexOf('|');
        return index < 0 ? "" : line.substring(index + 1);
    }

    static String escape(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : (text == null ? "" : text).toCharArray()) {
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '|' -> out.append("\\p");
                case '\n' -> out.append("\\n");
                case '\r' -> { }
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    static String unescape(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char next = text.charAt(++i);
                out.append(switch (next) {
                    case 'p' -> '|';
                    case 'n' -> '\n';
                    default -> next;
                });
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
