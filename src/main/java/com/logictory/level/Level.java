package com.logictory.level;

import java.util.List;

/**
 * A playable level: campaign or custom. The goal table is an explicit list of
 * {@link GoalRow}s, so a level may test only some of the possible input
 * combinations, in any order. Campaign levels list every combination in counting order.
 *
 * @param category     the chapter this level belongs to ({@link LevelCategory#CUSTOM} for editor levels)
 * @param number       1-based position within the category (0 for custom levels)
 * @param name         title shown to the player
 * @param description  short instructions shown with the goal table
 * @param inputLabels  names of the input gates, in goal-table column order
 * @param outputLabels names of the output gates, in goal-table column order
 * @param rows         the goal table, in display order
 * @param gateLimits   which gates the player may use, and how many
 */
public record Level(LevelCategory category, int number, String name, String description,
                    List<String> inputLabels, List<String> outputLabels, List<GoalRow> rows,
                    GateLimits gateLimits) {
    /** Largest number of inputs or outputs a level may have. */
    public static final int MAX_PINS = 8;

    /** Copies every collection so the level is fully immutable. */
    public Level {
        inputLabels = List.copyOf(inputLabels);
        outputLabels = List.copyOf(outputLabels);
        rows = List.copyOf(rows);
        gateLimits = gateLimits == null ? GateLimits.none() : gateLimits;
    }

    /** A level without gate limits. */
    public Level(LevelCategory category, int number, String name, String description,
                 List<String> inputLabels, List<String> outputLabels, List<GoalRow> rows) {
        this(category, number, name, description, inputLabels, outputLabels, rows, GateLimits.none());
    }

    public int inputCount() {
        return inputLabels.size();
    }

    public int outputCount() {
        return outputLabels.size();
    }

    /** Number of goal-table rows. */
    public int rowCount() {
        return rows.size();
    }

    /** The goal row at display position {@code row}. */
    public GoalRow row(int row) {
        return rows.get(row);
    }

    /** Whether the gate in {@code inputIndex} is on for the given table row. */
    public boolean inputValue(int row, int inputIndex) {
        return isInputOn(rows.get(row).inputMask(), inputIndex, inputCount());
    }

    /** Whether output {@code outputIndex} is expected to be on for the given table row. */
    public boolean outputValue(int row, int outputIndex) {
        return (rows.get(row).outputBits() & (1 << outputIndex)) != 0;
    }

    /** Stable identifier such as {@code BASIC.3}, used for saved progress. */
    public String key() {
        return category.name() + "." + number;
    }

    /** The level number zero-padded to two digits, e.g. {@code 07}. */
    public String displayNumber() {
        return String.format("%02d", number);
    }

    /**
     * Decodes one input value from an input mask. Input 0 is the most significant of the
     * {@code inputCount} bits, so masks count up in the same order as a full goal table.
     */
    public static boolean isInputOn(int mask, int inputIndex, int inputCount) {
        return ((mask >> (inputCount - 1 - inputIndex)) & 1) != 0;
    }

    /** Inverse of {@link #isInputOn}: sets or clears one input in {@code mask}. */
    public static int withInput(int mask, int inputIndex, int inputCount, boolean on) {
        int bit = 1 << (inputCount - 1 - inputIndex);
        return on ? mask | bit : mask & ~bit;
    }
}
