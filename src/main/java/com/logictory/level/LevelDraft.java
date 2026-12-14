package com.logictory.level;

import com.logictory.game.GateType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Mutable, UI-independent state of the level editor. Rows are free-form: any number of
 * them, in any order, each with its own input combination and expected outputs.
 * Resizing the inputs or outputs keeps existing rows, adding new pins as 0.
 */
public final class LevelDraft {
    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 500;
    public static final int MAX_LABEL_LENGTH = 8;

    private static final String DEFAULT_INPUT_LABELS = "ABCDEFGH";
    private static final List<String> DEFAULT_OUTPUT_LABELS =
            List.of("Y", "Z", "Q", "R", "S", "T", "U", "V");
    private static final Pattern LABEL_PATTERN = Pattern.compile("[A-Za-z0-9_]+");

    private String name = "";
    private String description = "";
    private final List<String> inputLabels = new ArrayList<>();
    private final List<String> outputLabels = new ArrayList<>();
    private final List<GoalRow> rows = new ArrayList<>();
    private GateLimits gateLimits = GateLimits.none();

    /** A new draft with 2 inputs, 1 output and no rows. */
    public LevelDraft() {
        setInputCount(2);
        setOutputCount(1);
    }

    /** A draft holding a copy of {@code level}'s definition. */
    public static LevelDraft of(Level level) {
        LevelDraft draft = new LevelDraft();
        draft.name = level.name();
        draft.description = level.description();
        draft.inputLabels.clear();
        draft.inputLabels.addAll(level.inputLabels());
        draft.outputLabels.clear();
        draft.outputLabels.addAll(level.outputLabels());
        draft.rows.addAll(level.rows());
        draft.gateLimits = level.gateLimits();
        return draft;
    }

    /** Makes this draft an exact copy of {@code other}. */
    public void replaceWith(LevelDraft other) {
        name = other.name;
        description = other.description;
        inputLabels.clear();
        inputLabels.addAll(other.inputLabels);
        outputLabels.clear();
        outputLabels.addAll(other.outputLabels);
        rows.clear();
        rows.addAll(other.rows);
        gateLimits = other.gateLimits;
    }

    // ---------------------------------------------------------------- properties

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public String description() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description == null ? "" : description;
    }

    public int inputCount() {
        return inputLabels.size();
    }

    public int outputCount() {
        return outputLabels.size();
    }

    public List<String> inputLabels() {
        return List.copyOf(inputLabels);
    }

    public List<String> outputLabels() {
        return List.copyOf(outputLabels);
    }

    public void setInputLabel(int index, String label) {
        inputLabels.set(index, label == null ? "" : label.trim());
    }

    public void setOutputLabel(int index, String label) {
        outputLabels.set(index, label == null ? "" : label.trim());
    }

    /**
     * Changes the number of inputs (clamped to 1..{@value Level#MAX_PINS}). Added inputs
     * are 0 in every row; removed inputs are dropped from the right. Rows that become
     * duplicates are kept, and reported by {@link #validate()}.
     */
    public void setInputCount(int count) {
        int next = clampPins(count);
        int previous = inputLabels.size();
        if (next == previous) {
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            GoalRow row = rows.get(i);
            int mask = next > previous ? row.inputMask() << (next - previous) : row.inputMask() >> (previous - next);
            rows.set(i, new GoalRow(mask, row.outputBits()));
        }
        while (inputLabels.size() < next) {
            inputLabels.add(String.valueOf(DEFAULT_INPUT_LABELS.charAt(inputLabels.size())));
        }
        while (inputLabels.size() > next) {
            inputLabels.removeLast();
        }
    }

    /** Changes the number of outputs (clamped to 1..{@value Level#MAX_PINS}); removed outputs are dropped. */
    public void setOutputCount(int count) {
        int next = clampPins(count);
        int keep = (1 << next) - 1;
        for (int i = 0; i < rows.size(); i++) {
            GoalRow row = rows.get(i);
            rows.set(i, new GoalRow(row.inputMask(), row.outputBits() & keep));
        }
        while (outputLabels.size() < next) {
            outputLabels.add(DEFAULT_OUTPUT_LABELS.get(outputLabels.size()));
        }
        while (outputLabels.size() > next) {
            outputLabels.removeLast();
        }
    }

    private static int clampPins(int count) {
        return Math.max(1, Math.min(Level.MAX_PINS, count));
    }

    // ---------------------------------------------------------------- gate limits

    public GateLimits gateLimits() {
        return gateLimits;
    }

    /**
     * Sets the limit for one gate type: {@code null} for unlimited, 0 to forbid it,
     * otherwise the largest number allowed.
     */
    public void setGateLimit(GateType type, Integer max) {
        Map<GateType, Integer> map = gateLimits.asMap();
        if (max == null) {
            map.remove(type);
        } else {
            map.put(type, max);
        }
        gateLimits = GateLimits.of(map);
    }

    public void clearGateLimits() {
        gateLimits = GateLimits.none();
    }

    // ---------------------------------------------------------------- rows

    public List<GoalRow> rows() {
        return List.copyOf(rows);
    }

    public int rowCount() {
        return rows.size();
    }

    /** Appends a row using the first input combination not already listed (all zeros if every one is). */
    public void addRow() {
        Set<Integer> used = new HashSet<>();
        rows.forEach(row -> used.add(row.inputMask()));
        int mask = 0;
        while (mask < (1 << inputCount()) && used.contains(mask)) {
            mask++;
        }
        rows.add(new GoalRow(mask < (1 << inputCount()) ? mask : 0, 0));
    }

    public void removeRow(int index) {
        rows.remove(index);
    }

    /** Swaps a row with its neighbour; {@code delta} is -1 (up) or +1 (down). Out-of-range moves are ignored. */
    public void moveRow(int index, int delta) {
        int target = index + delta;
        if (index < 0 || index >= rows.size() || target < 0 || target >= rows.size()) {
            return;
        }
        GoalRow row = rows.remove(index);
        rows.add(target, row);
    }

    public void setInput(int rowIndex, int inputIndex, boolean on) {
        GoalRow row = rows.get(rowIndex);
        rows.set(rowIndex, new GoalRow(Level.withInput(row.inputMask(), inputIndex, inputCount(), on),
                row.outputBits()));
    }

    public void setOutput(int rowIndex, int outputIndex, boolean on) {
        GoalRow row = rows.get(rowIndex);
        int bit = 1 << outputIndex;
        rows.set(rowIndex, new GoalRow(row.inputMask(), on ? row.outputBits() | bit : row.outputBits() & ~bit));
    }

    public boolean input(int rowIndex, int inputIndex) {
        return Level.isInputOn(rows.get(rowIndex).inputMask(), inputIndex, inputCount());
    }

    public boolean output(int rowIndex, int outputIndex) {
        return (rows.get(rowIndex).outputBits() & (1 << outputIndex)) != 0;
    }

    /** Appends every input combination not yet listed (outputs 0), keeping existing rows and order. */
    public void fillMissingRows() {
        Set<Integer> used = new HashSet<>();
        rows.forEach(row -> used.add(row.inputMask()));
        for (int mask = 0; mask < (1 << inputCount()); mask++) {
            if (used.add(mask)) {
                rows.add(new GoalRow(mask, 0));
            }
        }
    }

    public void clearRows() {
        rows.clear();
    }

    /** Indexes of rows whose input combination also appears in an earlier row. */
    public Set<Integer> duplicateRows() {
        Set<Integer> seen = new HashSet<>();
        Set<Integer> duplicates = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            if (!seen.add(rows.get(i).inputMask())) {
                duplicates.add(i);
            }
        }
        return duplicates;
    }

    // ---------------------------------------------------------------- validation

    /** Problems that prevent testing or uploading; empty when the draft is playable. */
    public List<String> validate() {
        List<String> problems = new ArrayList<>();
        String cleanName = name.trim();
        if (cleanName.isEmpty()) {
            problems.add("Give the level a name.");
        } else if (cleanName.length() > MAX_NAME_LENGTH) {
            problems.add("The name must be " + MAX_NAME_LENGTH + " characters or fewer.");
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            problems.add("The description must be " + MAX_DESCRIPTION_LENGTH + " characters or fewer.");
        }
        Set<String> seenLabels = new HashSet<>();
        List<String> allLabels = new ArrayList<>(inputLabels);
        allLabels.addAll(outputLabels);
        for (String label : allLabels) {
            if (label.isEmpty()) {
                problems.add("Every input and output needs a label.");
                break;
            }
            if (label.length() > MAX_LABEL_LENGTH || !LABEL_PATTERN.matcher(label).matches()) {
                problems.add("Label \"" + label + "\" must be 1-" + MAX_LABEL_LENGTH
                        + " letters, digits or underscores.");
                break;
            }
            if (!seenLabels.add(label.toUpperCase())) {
                problems.add("Label \"" + label + "\" is used twice.");
                break;
            }
        }
        if (rows.isEmpty()) {
            problems.add("Add at least one goal row.");
        }
        Set<Integer> duplicates = duplicateRows();
        if (!duplicates.isEmpty()) {
            problems.add("Row " + (duplicates.iterator().next() + 1)
                    + " repeats an input combination from an earlier row.");
        }
        return problems;
    }

    /** The draft as a playable custom level. Call {@link #validate()} first. */
    public Level toLevel() {
        return new Level(LevelCategory.CUSTOM, 0, name.trim(), description.trim(),
                inputLabels, outputLabels, rows, gateLimits);
    }

    /**
     * Text that changes whenever anything that affects solving changes (pins, rows and gate limits, not
     * the name or description); used to invalidate the author's verification.
     */
    public String fingerprint() {
        return fingerprint(toLevel());
    }

    /** The {@link #fingerprint()} of an existing level. */
    public static String fingerprint(Level level) {
        return LevelCodec.encode(new Level(LevelCategory.CUSTOM, 0, "", "",
                level.inputLabels(), level.outputLabels(), level.rows(), level.gateLimits()));
    }
}
