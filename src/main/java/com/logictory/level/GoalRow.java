package com.logictory.level;

/**
 * One row of a level's goal table: an input combination and the outputs expected for it.
 *
 * <p>{@code inputMask} stores input 0 in the most significant of the level's input bits,
 * matching the left-to-right column order of the goal table. {@code outputBits} stores
 * output 0 in bit 0.</p>
 *
 * @param inputMask  packed input values (see {@link Level#isInputOn(int, int, int)})
 * @param outputBits packed expected outputs, first output in bit 0
 */
public record GoalRow(int inputMask, int outputBits) {
}
