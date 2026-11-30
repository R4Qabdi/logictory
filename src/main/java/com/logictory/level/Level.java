package com.logictory.level;

import java.util.List;

/**
 * A campaign level. {@code outputBits[mask]} stores the expected outputs for one
 * input combination, packed with the first output in bit 0. Input 0 is the most
 * significant bit of {@code mask}, matching the order shown in the goal table.
 */
public record Level(LevelCategory category, int number, String name, String description,
                    List<String> inputLabels, List<String> outputLabels, int[] outputBits) {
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

    public int outputBits(int mask) {
        return outputBits[mask];
    }

    public int rowCount() {
        return 1 << inputCount();
    }

    /** Whether the gate in {@code inputIndex} is on for the given table row. */
    public boolean inputValue(int mask, int inputIndex) {
        return ((mask >> (inputCount() - 1 - inputIndex)) & 1) != 0;
    }

    public boolean outputValue(int mask, int outputIndex) {
        return (outputBits[mask] & (1 << outputIndex)) != 0;
    }

    public String key() {
        return category.name() + "." + number;
    }

    public String displayNumber() {
        return String.format("%02d", number);
    }

    @Override
    public int[] outputBits() {
        return outputBits.clone();
    }
}
