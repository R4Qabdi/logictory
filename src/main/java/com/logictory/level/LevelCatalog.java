package com.logictory.level;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The built-in campaign: 30 levels in each of the three categories. Each level is
 * defined by its goal expressions; the truth table is generated once at startup.
 */
public final class LevelCatalog {
    private static final Map<LevelCategory, List<Level>> LEVELS = buildLevels();

    private LevelCatalog() {
    }

    public static List<Level> levels(LevelCategory category) {
        return LEVELS.get(category);
    }

    public static List<Level> all() {
        List<Level> all = new ArrayList<>(90);
        for (LevelCategory category : LevelCategory.values()) {
            all.addAll(LEVELS.get(category));
        }
        return List.copyOf(all);
    }

    public static Level level(LevelCategory category, int number) {
        if (number < 1 || number > 30) {
            throw new IllegalArgumentException("Level number out of range: " + number);
        }
        return LEVELS.get(category).get(number - 1);
    }

    public static Level next(Level level) {
        if (level.number() >= 30) {
            return null;
        }
        return level(level.category(), level.number() + 1);
    }

    private static Map<LevelCategory, List<Level>> buildLevels() {
        Map<LevelCategory, List<Level>> map = new EnumMap<>(LevelCategory.class);
        map.put(LevelCategory.BASIC, build(LevelCategory.BASIC, basicSpecs()));
        map.put(LevelCategory.COMBINATION, build(LevelCategory.COMBINATION, combinationSpecs()));
        map.put(LevelCategory.CHALLENGES, build(LevelCategory.CHALLENGES, challengeSpecs()));
        return map;
    }

    private static List<Level> build(LevelCategory category, List<Spec> specs) {
        List<Level> levels = new ArrayList<>(specs.size());
        for (int i = 0; i < specs.size(); i++) {
            levels.add(toLevel(category, i + 1, specs.get(i)));
        }
        return List.copyOf(levels);
    }

    private static Level toLevel(LevelCategory category, int number, Spec spec) {
        int inputCount = spec.inputs().size();
        int outputCount = spec.outputs().size();
        if (spec.expressions().size() != outputCount) {
            throw new IllegalStateException("Level " + number + " has mismatched outputs.");
        }
        int[] outputs = new int[1 << inputCount];
        for (int mask = 0; mask < outputs.length; mask++) {
            Map<Character, Boolean> values = new HashMap<>();
            for (int input = 0; input < inputCount; input++) {
                boolean value = ((mask >> (inputCount - 1 - input)) & 1) != 0;
                values.put(spec.inputs().get(input).charAt(0), value);
            }
            int packed = 0;
            for (int output = 0; output < outputCount; output++) {
                if (BooleanExpression.evaluate(spec.expressions().get(output), values)) {
                    packed |= 1 << output;
                }
            }
            outputs[mask] = packed;
        }
        return new Level(category, number, spec.name(), description(category),
                spec.inputs(), spec.outputs(), outputs);
    }

    private static String description(LevelCategory category) {
        return switch (category) {
            case BASIC -> "Combine basic gates so the circuit matches every goal row.";
            case COMBINATION -> "Build a larger circuit whose outputs match the goal table.";
            case CHALLENGES -> "Design a complete circuit that satisfies every goal row.";
        };
    }

    private static Spec spec(String name, String inputs, String outputs, String... expressions) {
        return new Spec(name, split(inputs), split(outputs), List.of(expressions));
    }

    private static List<String> split(String csv) {
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .toList();
    }

    private static List<Spec> basicSpecs() {
        return List.of(
                spec("First Signal", "A", "Y", "A"),
                spec("Inverter", "A", "Y", "!A"),
                spec("AND Gate", "A,B", "Y", "A & B"),
                spec("OR Gate", "A,B", "Y", "A | B"),
                spec("NAND Gate", "A,B", "Y", "!(A & B)"),
                spec("NOR Gate", "A,B", "Y", "!(A | B)"),
                spec("XOR Gate", "A,B", "Y", "A ^ B"),
                spec("XNOR Gate", "A,B", "Y", "!(A ^ B)"),
                spec("A AND NOT B", "A,B", "Y", "A & !B"),
                spec("NOT A AND B", "A,B", "Y", "!A & B"),
                spec("A OR NOT B", "A,B", "Y", "A | !B"),
                spec("NOT A OR B", "A,B", "Y", "!A | B"),
                spec("Three-Input AND", "A,B,C", "Y", "A & B & C"),
                spec("Three-Input OR", "A,B,C", "Y", "A | B | C"),
                spec("Three-Input NAND", "A,B,C", "Y", "!(A & B & C)"),
                spec("Three-Input NOR", "A,B,C", "Y", "!(A | B | C)"),
                spec("Odd Parity", "A,B,C", "Y", "A ^ B ^ C"),
                spec("Even Parity", "A,B,C", "Y", "!(A ^ B ^ C)"),
                spec("Majority Gate", "A,B,C", "Y", "A & B | A & C | B & C"),
                spec("At Most One", "A,B,C", "Y", "!(A & B | A & C | B & C)"),
                spec("Exactly One", "A,B,C", "Y",
                        "A & !B & !C | !A & B & !C | !A & !B & C"),
                spec("Exactly Two", "A,B,C", "Y",
                        "A & B & !C | A & !B & C | !A & B & C"),
                spec("A AND (B OR C)", "A,B,C", "Y", "A & (B | C)"),
                spec("A OR (B AND C)", "A,B,C", "Y", "A | B & C"),
                spec("(A AND B) OR C", "A,B,C", "Y", "A & B | C"),
                spec("(A OR B) AND C", "A,B,C", "Y", "(A | B) & C"),
                spec("A XOR (B AND C)", "A,B,C", "Y", "A ^ (B & C)"),
                spec("A XNOR (B OR C)", "A,B,C", "Y", "!(A ^ (B | C))"),
                spec("A AND (B XOR C)", "A,B,C", "Y", "A & (B ^ C)"),
                spec("A OR (B XOR C)", "A,B,C", "Y", "A | (B ^ C)")
        );
    }

    private static List<Spec> combinationSpecs() {
        return List.of(
                spec("2:1 Multiplexer", "S,A,B", "Y", "(S & B) | (!S & A)"),
                spec("Inverted 2:1 Mux", "S,A,B", "Y", "(!S & B) | (S & A)"),
                spec("Half Adder", "A,B", "Sum,Carry", "A ^ B", "A & B"),
                spec("Half Subtractor", "A,B", "Diff,Borrow", "A ^ B", "!A & B"),
                spec("Full Adder", "A,B,C", "Sum,Cout",
                        "A ^ B ^ C", "A & B | C & (A ^ B)"),
                spec("Full Subtractor", "A,B,C", "Diff,Bout",
                        "A ^ B ^ C", "!A & B | !(A ^ B) & C"),
                spec("1-Bit Comparator", "A,B", "GT,EQ,LT",
                        "A & !B", "!(A ^ B)", "!A & B"),
                spec("Mux with Enable", "E,S,A,B", "Y", "E & ((S & B) | (!S & A))"),
                spec("AND with Enable", "E,A,B", "Y", "E & A & B"),
                spec("OR with Enable", "E,A,B", "Y", "E & (A | B)"),
                spec("XOR with Enable", "E,A,B", "Y", "E & (A ^ B)"),
                spec("2-Bit Equality", "A,B,C,D", "EQ",
                        "!(A ^ C) & !(B ^ D)"),
                spec("2-Bit Greater Than", "A,B,C,D", "GT",
                        "A & !C | !(A ^ C) & B & !D"),
                spec("2-Bit Less Than", "A,B,C,D", "LT",
                        "!A & C | !(A ^ C) & !B & D"),
                spec("2-Bit Increment", "A,B", "S1,S0,Cout",
                        "A ^ B", "!B", "A & B"),
                spec("2-Bit Decrement", "A,B", "S1,S0,Bout",
                        "A ^ !B", "!B", "!A & !B"),
                spec("2-Bit AND", "A,B,C,D", "Y1,Y0", "A & C", "B & D"),
                spec("2-Bit OR", "A,B,C,D", "Y1,Y0", "A | C", "B | D"),
                spec("2-Bit XOR", "A,B,C,D", "Y1,Y0", "A ^ C", "B ^ D"),
                spec("2-Bit Adder", "A,B,C,D", "S1,S0,Cout",
                        "A ^ C ^ (B & D)", "B ^ D", "A & C | (B & D) & (A ^ C)"),
                spec("2-Bit Subtractor", "A,B,C,D", "D1,D0,Bout",
                        "A ^ C ^ (!B & D)", "B ^ D", "!A & C | (!B & D) & !(A ^ C)"),
                spec("3-Input Majority", "A,B,C", "Y", "A & B | A & C | B & C"),
                spec("3-Input Exactly One", "A,B,C", "Y",
                        "A & !B & !C | !A & B & !C | !A & !B & C"),
                spec("3-Input Exactly Two", "A,B,C", "Y",
                        "A & B & !C | A & !B & C | !A & B & C"),
                spec("4-Input AND", "A,B,C,D", "Y", "A & B & C & D"),
                spec("4-Input OR", "A,B,C,D", "Y", "A | B | C | D"),
                spec("4-Input XOR", "A,B,C,D", "Y", "A ^ B ^ C ^ D"),
                spec("4-Input Majority", "A,B,C,D", "Y",
                        "A & B & C | A & B & D | A & C & D | B & C & D"),
                spec("Four-Bit Equality", "A,B,C,D", "Y",
                        "!(A ^ B) & !(A ^ C) & !(A ^ D)"),
                spec("4-Input Even Parity", "A,B,C,D", "Y", "!(A ^ B ^ C ^ D)")
        );
    }

    private static List<Spec> challengeSpecs() {
        return List.of(
                spec("Full Adder Stage", "A,B,C", "Sum,Cout",
                        "A ^ B ^ C", "A & B | C & (A ^ B)"),
                spec("Full Subtractor Stage", "A,B,C", "Diff,Bout",
                        "A ^ B ^ C", "!A & B | !(A ^ B) & C"),
                spec("2-Bit Adder", "A,B,C,D", "S1,S0,Cout",
                        "A ^ C ^ (B & D)", "B ^ D", "A & C | (B & D) & (A ^ C)"),
                spec("2-Bit Subtractor", "A,B,C,D", "D1,D0,Bout",
                        "A ^ C ^ (!B & D)", "B ^ D", "!A & C | (!B & D) & !(A ^ C)"),
                spec("2-Bit Comparator", "A,B,C,D", "GT,EQ,LT",
                        "A & !C | !(A ^ C) & B & !D",
                        "!(A ^ C) & !(B ^ D)",
                        "!A & C | !(A ^ C) & !B & D"),
                spec("2-Bit Equality", "A,B,C,D", "EQ", "!(A ^ C) & !(B ^ D)"),
                spec("2-Bit Greater Than", "A,B,C,D", "GT",
                        "A & !C | !(A ^ C) & B & !D"),
                spec("4-Bit Odd Parity", "A,B,C,D", "Y", "A ^ B ^ C ^ D"),
                spec("4-Bit Even Parity", "A,B,C,D", "Y", "!(A ^ B ^ C ^ D)"),
                spec("All Ones", "A,B,C,D", "Y", "A & B & C & D"),
                spec("All Zeros", "A,B,C,D", "Y", "!(A | B | C | D)"),
                spec("Exactly Two Ones", "A,B,C,D", "Y",
                        "A & B & !C & !D | A & !B & C & !D | A & !B & !C & D"
                                + " | !A & B & C & !D | !A & B & !C & D | !A & !B & C & D"),
                spec("Exactly Three Ones", "A,B,C,D", "Y",
                        "A & B & C & !D | A & B & !C & D | A & !B & C & D | !A & B & C & D"),
                spec("At Least Two Ones", "A,B,C,D", "Y",
                        "A & B | A & C | A & D | B & C | B & D | C & D"),
                spec("At Most Two Ones", "A,B,C,D", "Y",
                        "!((A & B & C) | (A & B & D) | (A & C & D) | (B & C & D))"),
                spec("2-Bit Increment", "A,B", "S1,S0,Cout",
                        "A ^ B", "!B", "A & B"),
                spec("2-Bit Decrement", "A,B", "S1,S0,Bout",
                        "A ^ !B", "!B", "!A & !B"),
                spec("Priority Encoder", "A,B", "Y1,Y0,Valid",
                        "A", "!A & B", "A | B"),
                spec("2-to-4 Decoder", "A,B", "O3,O2,O1,O0",
                        "A & B", "A & !B", "!A & B", "!A & !B"),
                spec("Gated 2:1 Mux", "E,S,A,B", "Y", "E & ((S & B) | (!S & A))"),
                spec("4-to-2 Priority Encoder", "A,B,C,D", "Y1,Y0,Valid",
                        "A | B", "A | !B & C", "A | B | C | D"),
                spec("2-Bit AND Unit", "A,B,C,D", "Y1,Y0", "A & C", "B & D"),
                spec("2-Bit OR Unit", "A,B,C,D", "Y1,Y0", "A | C", "B | D"),
                spec("2-Bit XOR Unit", "A,B,C,D", "Y1,Y0", "A ^ C", "B ^ D"),
                spec("2-Bit Multiplier", "A,B,C,D", "P3,P2,P1,P0",
                        "(A & C) & ((A & D) & (B & C))",
                        "(A & C) ^ ((A & D) & (B & C))",
                        "(A & D) ^ (B & C)",
                        "B & D"),
                spec("One-Hot Detector", "A,B,C,D", "Y",
                        "A & !B & !C & !D | !A & B & !C & !D"
                                + " | !A & !B & C & !D | !A & !B & !C & D"),
                spec("No Adjacent Ones", "A,B,C,D", "Y",
                        "!(A & B) & !(B & C) & !(C & D)"),
                spec("Adjacent Pair Detector", "A,B,C,D", "Y",
                        "(A & B) | (B & C) | (C & D)"),
                spec("Either Greater", "A,B,C,D", "Y", "(A & !B) | (C & !D)"),
                spec("Pair Majority", "A,B,C,D", "Y", "(A & B) | (C & D)")
        );
    }

    private record Spec(String name, List<String> inputs, List<String> outputs,
                        List<String> expressions) {
    }
}
