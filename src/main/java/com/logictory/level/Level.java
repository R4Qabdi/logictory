package com.logictory.level;

import java.util.List;

/**
 * A campaign level. {@code outputBits[mask]} stores the expected outputs for one
 * input combination, packed with the first output in bit 0. Input 0 is the most
 * significant bit of {@code mask}, matching the order shown in the goal table.
 *
 * @param category     the chapter this level belongs to
 * @param number       1-based position within the category
 * @param name         title shown to the player
 * @param description  short instructions shown with the goal table
 * @param inputLabels  names of the input gates, in goal-table column order
 * @param outputLabels names of the output gates, in goal-table column order
 * @param outputBits   expected outputs per table row (see class comment for the packing)
 */
public record Level(LevelCategory category, int number, String name, String description,
                    List<String> inputLabels, List<String> outputLabels, int[] outputBits) {
    /** Copies every collection so the level is fully immutable. */
    public Level {
        inputLabels = List.copyOf(inputLabels);
        outputLabels = List.copyOf(outputLabels);
        outputBits = outputBits.clone();
    }

    public int inputCount() {
        return inputLabels.size();
    }

    public int outputCount() {
        return outputLabels.size();
    }

    /** The packed expected outputs for one table row. */
    public int outputBits(int mask) {
        return outputBits[mask];
    }

    /** Number of goal-table rows: one per input combination. */
    public int rowCount() {
        return 1 << inputCount();
    }

    /** Whether the gate in {@code inputIndex} is on for the given table row. */
    public boolean inputValue(int mask, int inputIndex) {
        return isInputOn(mask, inputIndex, inputCount());
    }

    /** Whether output {@code outputIndex} is expected to be on for the given table row. */
    public boolean outputValue(int mask, int outputIndex) {
        return (outputBits[mask] & (1 << outputIndex)) != 0;
    }

    /** Stable identifier such as {@code BASIC.3}, used for saved progress. */
    public String key() {
        return category.name() + "." + number;
    }

    /** The level number zero-padded to two digits, e.g. {@code 07}. */
    public String displayNumber() {
        return String.format("%02d", number);
    }

    /** Returns a copy so callers cannot mutate the goal table. */
    @Override
    public int[] outputBits() {
        return outputBits.clone();
    }

    /**
     * Decodes one input value from a table row. Input 0 is the most significant of the
     * {@code inputCount} bits, so rows count up in the same order as the goal table.
     */
    static boolean isInputOn(int mask, int inputIndex, int inputCount) {
        return ((mask >> (inputCount - 1 - inputIndex)) & 1) != 0;
    }
}
