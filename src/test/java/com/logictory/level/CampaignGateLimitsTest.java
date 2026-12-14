package com.logictory.level;

import com.logictory.game.Circuit;
import com.logictory.game.Gate;
import com.logictory.game.GateType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every campaign level with gate limits must still be solvable: each one has a reference
 * solution here, built gate by gate and graded by {@link LevelChecker} (which enforces the limits).
 *
 * <p>Solutions are lines {@code name=OP(x,y)}, {@code name=OP(x)} or {@code name=x}, where
 * {@code x}/{@code y} are input labels or earlier names; a name equal to an output label
 * is wired to that output.</p>
 */
class CampaignGateLimitsTest {

    private static final Map<String, List<String>> SOLUTIONS = new HashMap<>();

    static {
        put("BASIC.1", "Y=A");
        put("BASIC.2", "Y=NOT(A)");
        put("BASIC.3", "Y=AND(A,B)");
        put("BASIC.4", "Y=OR(A,B)");
        put("BASIC.5", "Y=NAND(A,B)");
        put("BASIC.6", "Y=NOR(A,B)");
        put("BASIC.7", "Y=XOR(A,B)");
        put("BASIC.8", "Y=XNOR(A,B)");
        put("BASIC.9", "n=NOT(B)", "Y=AND(A,n)");
        put("BASIC.10", "n=NOT(A)", "Y=AND(n,B)");
        put("BASIC.11", "n=NOT(B)", "Y=OR(A,n)");
        put("BASIC.12", "n=NOT(A)", "Y=OR(n,B)");
        put("BASIC.13", "t=AND(A,B)", "Y=AND(t,C)");
        put("BASIC.14", "t=OR(A,B)", "Y=OR(t,C)");
        put("BASIC.15", "t=AND(A,B)", "Y=NAND(t,C)");
        put("BASIC.16", "t=OR(A,B)", "Y=NOR(t,C)");
        put("BASIC.17", "t=XOR(A,B)", "Y=XOR(t,C)");
        put("BASIC.18", "t=XOR(A,B)", "Y=XNOR(t,C)");
        put("BASIC.19", "ab=AND(A,B)", "ac=AND(A,C)", "bc=AND(B,C)", "o=OR(ab,ac)", "Y=OR(o,bc)");
        put("BASIC.20", "ab=AND(A,B)", "ac=AND(A,C)", "bc=AND(B,C)", "o=OR(ab,ac)", "Y=NOR(o,bc)");
        put("BASIC.21", "p=XOR(A,B)", "x=XOR(p,C)", "ab=AND(A,B)", "abc=AND(ab,C)", "n=NOT(abc)",
                "Y=AND(x,n)");
        put("BASIC.22", "ab=AND(A,B)", "ac=AND(A,C)", "bc=AND(B,C)", "o=OR(ab,ac)", "m=OR(o,bc)",
                "abc=AND(ab,C)", "n=NOT(abc)", "Y=AND(m,n)");
        put("BASIC.23", "t=OR(B,C)", "Y=AND(A,t)");
        put("BASIC.24", "t=AND(B,C)", "Y=OR(A,t)");
        put("BASIC.25", "t=AND(A,B)", "Y=OR(t,C)");
        put("BASIC.26", "t=OR(A,B)", "Y=AND(t,C)");
        put("BASIC.27", "t=AND(B,C)", "Y=XOR(A,t)");
        put("BASIC.28", "t=OR(B,C)", "Y=XNOR(A,t)");
        put("BASIC.29", "t=XOR(B,C)", "Y=AND(A,t)");
        put("BASIC.30", "t=XOR(B,C)", "Y=OR(A,t)");

        put("INTERMEDIATE.1", "Y=NAND(A,A)");
        put("INTERMEDIATE.2", "t=NAND(A,B)", "Y=NAND(t,t)");
        put("INTERMEDIATE.3", "na=NAND(A,A)", "nb=NAND(B,B)", "Y=NAND(na,nb)");
        put("INTERMEDIATE.4", "Y=NOR(A,A)");
        put("INTERMEDIATE.5", "t=NOR(A,B)", "Y=NOR(t,t)");
        put("INTERMEDIATE.6", "na=NOR(A,A)", "nb=NOR(B,B)", "Y=NOR(na,nb)");
        put("INTERMEDIATE.7", "X=B", "Y=A");
        put("INTERMEDIATE.8", "Out=A", "Inv=NOT(A)");
        put("INTERMEDIATE.9", "Hi=OR(A,B)", "Lo=AND(A,B)");
        put("INTERMEDIATE.10", "Diff=XOR(A,B)", "Same=NOT(Diff)");
        put("INTERMEDIATE.11", "a=AND(A,B)", "Y=NOT(a)");
        put("INTERMEDIATE.12", "o=OR(A,B)", "Y=NOT(o)");
        put("INTERMEDIATE.13", "o=OR(A,B)", "a=AND(A,B)", "n=NOT(a)", "Y=AND(o,n)");
        put("INTERMEDIATE.14", "x=XOR(A,B)", "Y=NOT(x)");
        put("INTERMEDIATE.15", "Y=XOR(D,I)");
        put("INTERMEDIATE.16", "nb=NAND(B,B)", "Y=NAND(A,nb)");
        put("INTERMEDIATE.17", "na=NOR(A,A)", "Y=NOR(na,B)");
        put("INTERMEDIATE.18", "x=XOR(A,B)", "Odd=XOR(x,C)", "Even=NOT(Odd)");
        put("INTERMEDIATE.19", "t=NAND(A,B)", "u=NAND(t,t)", "v=NAND(u,C)", "Y=NAND(v,v)");
        put("INTERMEDIATE.20", "t=NOR(A,B)", "u=NOR(t,t)", "v=NOR(u,C)", "Y=NOR(v,v)");
        put("INTERMEDIATE.21", "n=NAND(B,C)", "t=NAND(A,n)", "Y=NAND(t,t)");
        put("INTERMEDIATE.22", "na=NOR(A,A)", "o=NOR(B,C)", "no=NOR(o,o)", "Y=NOR(na,no)");
        put("INTERMEDIATE.23", "x=XOR(A,B)", "y=XOR(B,C)", "Y=NOR(x,y)");
        put("INTERMEDIATE.24", "x=XOR(A,B)", "y=XOR(B,C)", "Y=OR(x,y)");
        put("INTERMEDIATE.25", "x=XOR(A,B)", "y=XOR(C,D)", "Y=AND(x,y)");
        put("INTERMEDIATE.26", "x=AND(A,B)", "y=AND(C,D)", "Y=NAND(x,y)");
        SOLUTIONS.put("INTERMEDIATE.27", nandXor("A", "B", "Y"));
        put("INTERMEDIATE.28", "n=NOR(A,B)", "p=NOR(A,n)", "q=NOR(B,n)", "e=NOR(p,q)", "Y=NOR(e,e)");
        List<String> xnor = new ArrayList<>(nandXor("A", "B", "x"));
        xnor.add("Y=NAND(x,x)");
        SOLUTIONS.put("INTERMEDIATE.29", xnor);
        put("INTERMEDIATE.30", "ab=NAND(A,B)", "ac=NAND(A,C)", "bc=NAND(B,C)", "x=NAND(ab,ac)",
                "nx=NAND(x,x)", "Y=NAND(nx,bc)");

        put("CHALLENGES.1", "p=XOR(A,B)", "Sum=XOR(p,C)", "ab=AND(A,B)", "cp=AND(C,p)", "Cout=OR(ab,cp)");
        put("CHALLENGES.3", "S0=XOR(B,D)", "bd=AND(B,D)", "ac=XOR(A,C)", "S1=XOR(ac,bd)",
                "a=AND(A,C)", "k=AND(bd,ac)", "Cout=OR(a,k)");
        put("CHALLENGES.6", "x=XOR(A,C)", "y=XOR(B,D)", "EQ=NOR(x,y)");
        List<String> parity = new ArrayList<>();
        parity.addAll(nandXor("A", "B", "x"));
        parity.addAll(nandXor("C", "D", "y"));
        parity.addAll(nandXor("x", "y", "Y"));
        SOLUTIONS.put("CHALLENGES.8", parity);
        put("CHALLENGES.9", "x=XOR(A,B)", "y=XOR(C,D)", "Y=XNOR(x,y)");
        put("CHALLENGES.10", "na=NOR(A,A)", "nb=NOR(B,B)", "nc=NOR(C,C)", "nd=NOR(D,D)",
                "ab=NOR(na,nb)", "cd=NOR(nc,nd)", "nab=NOR(ab,ab)", "ncd=NOR(cd,cd)", "Y=NOR(nab,ncd)");
        put("CHALLENGES.11", "na=NAND(A,A)", "nb=NAND(B,B)", "nc=NAND(C,C)", "nd=NAND(D,D)",
                "ab=NAND(na,nb)", "cd=NAND(nc,nd)", "nab=NAND(ab,ab)", "ncd=NAND(cd,cd)",
                "t=NAND(nab,ncd)", "Y=NAND(t,t)");
        put("CHALLENGES.16", "S1=XOR(A,B)", "S0=NOT(B)", "Cout=AND(A,B)");
        put("CHALLENGES.19", "na=NOT(A)", "nb=NOT(B)", "O3=AND(A,B)", "O2=AND(A,nb)", "O1=AND(na,B)",
                "O0=AND(na,nb)");
        put("CHALLENGES.30", "x=NAND(A,B)", "y=NAND(C,D)", "Y=NAND(x,y)");
    }

    private static void put(String key, String... lines) {
        SOLUTIONS.put(key, List.of(lines));
    }

    /** XOR from four NANDs. */
    private static List<String> nandXor(String a, String b, String out) {
        String n = out + "n";
        return List.of(n + "=NAND(" + a + "," + b + ")", out + "p=NAND(" + a + "," + n + ")",
                out + "q=NAND(" + b + "," + n + ")", out + "=NAND(" + out + "p," + out + "q)");
    }

    @Test
    void everyLimitedCampaignLevelHasAWorkingSolution() {
        int limited = 0;
        for (Level level : LevelCatalog.all()) {
            if (level.gateLimits().isEmpty()) {
                continue;
            }
            limited++;
            List<String> solution = SOLUTIONS.get(level.key());
            assertNotNull(solution, "No reference solution for limited level " + level.key());
            LevelChecker.Result result = solve(level, solution);
            assertTrue(result.solved(), level.key() + " " + level.name() + ": " + result.message());
        }
        assertEquals(SOLUTIONS.size(), limited, "A solution exists for a level that has no limits");
    }

    @Test
    void basicLevelsOnlyOfferTheGatesTheyNeed() {
        for (Level level : LevelCatalog.levels(LevelCategory.BASIC)) {
            assertTrue(!level.gateLimits().isEmpty(), level.key() + " should restrict its palette");
        }
    }

    @Test
    void intermediateLevelsAllHaveGateRules() {
        List<Level> levels = LevelCatalog.levels(LevelCategory.INTERMEDIATE);
        assertEquals(30, levels.size());
        for (Level level : levels) {
            assertTrue(!level.gateLimits().isEmpty(), level.key() + " should have gate rules");
        }
    }

    @Test
    void campaignLevelNamesAreUniqueAcrossChapters() {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Level level : LevelCatalog.levels(LevelCategory.INTERMEDIATE)) {
            names.add(level.name());
        }
        for (LevelCategory other : List.of(LevelCategory.BASIC, LevelCategory.COMBINATION, LevelCategory.CHALLENGES)) {
            for (Level level : LevelCatalog.levels(other)) {
                assertTrue(!names.contains(level.name()), "Intermediate reuses the name " + level.name());
            }
        }
    }

    @Test
    void breakingALimitFailsEvenWithCorrectLogic() {
        // Pair Majority with AND/OR is logically right but only NAND is allowed.
        Level level = LevelCatalog.level(LevelCategory.CHALLENGES, 30);
        LevelChecker.Result result = solve(level, List.of("x=AND(A,B)", "y=AND(C,D)", "Y=OR(x,y)"));
        assertTrue(!result.solved() && result.message().contains("not allowed"), result.message());
    }

    private static final Pattern LINE = Pattern.compile("(\\w+)=(?:(\\w+)\\((\\w+)(?:,(\\w+))?\\)|(\\w+))");

    private static LevelChecker.Result solve(Level level, List<String> lines) {
        Circuit circuit = new Circuit();
        circuit.restore(LevelBoard.startingState(level));
        List<Integer> inputIds = LevelBoard.inputIds(level);
        List<Integer> outputIds = LevelBoard.outputIds(level);
        Map<String, Integer> nodes = new HashMap<>();
        for (int i = 0; i < inputIds.size(); i++) {
            nodes.put(level.inputLabels().get(i), inputIds.get(i));
        }
        int x = 100;
        for (String line : lines) {
            Matcher m = LINE.matcher(line);
            assertTrue(m.matches(), "Bad solution line: " + line);
            int node;
            if (m.group(5) != null) {
                node = node(nodes, m.group(5));
            } else {
                Gate gate = circuit.addGate(GateType.valueOf(m.group(2)), x += 20, 0);
                circuit.connect(node(nodes, m.group(3)), gate.id(), 0);
                if (m.group(4) != null) {
                    circuit.connect(node(nodes, m.group(4)), gate.id(), 1);
                }
                node = gate.id();
            }
            nodes.put(m.group(1), node);
            int output = level.outputLabels().indexOf(m.group(1));
            if (output >= 0) {
                circuit.connect(node, outputIds.get(output), 0);
            }
        }
        return LevelChecker.check(circuit, level, inputIds, outputIds);
    }

    private static int node(Map<String, Integer> nodes, String name) {
        Integer id = nodes.get(name);
        assertNotNull(id, "Unknown node " + name);
        return id;
    }
}
