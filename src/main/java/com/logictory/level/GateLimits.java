package com.logictory.level;

import com.logictory.game.Circuit;
import com.logictory.game.Gate;
import com.logictory.game.GateType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Per-gate-type rules for a level, e.g. "NAND only" or "at most 2 OR gates". A gate type
 * without an entry may be used freely; an entry of 0 forbids it; any other entry is the
 * largest number of that gate the board may hold. INPUT and OUTPUT are fixed by the level
 * and never limited.
 */
public final class GateLimits {
    /** Gates a player may place in a level, in palette order; only these can be limited. */
    public static final List<GateType> PLAYABLE = List.of(
            GateType.NOT, GateType.AND, GateType.OR, GateType.NAND,
            GateType.NOR, GateType.XOR, GateType.XNOR);

    /** Highest limit the editor offers and the codec accepts. */
    public static final int MAX_LIMIT = 99;

    private static final GateLimits NONE = new GateLimits(Map.of());

    private final Map<GateType, Integer> limits;

    private GateLimits(Map<GateType, Integer> limits) {
        EnumMap<GateType, Integer> copy = new EnumMap<>(GateType.class);
        limits.forEach((type, max) -> {
            if (!PLAYABLE.contains(type)) {
                throw new IllegalArgumentException(type + " cannot be limited.");
            }
            if (max == null || max < 0 || max > MAX_LIMIT) {
                throw new IllegalArgumentException("Gate limit must be 0 to " + MAX_LIMIT + ".");
            }
            copy.put(type, max);
        });
        this.limits = copy;
    }

    /** No restrictions. */
    public static GateLimits none() {
        return NONE;
    }

    /** Limits from a map of gate type to maximum count (0 = not allowed). */
    public static GateLimits of(Map<GateType, Integer> limits) {
        return limits.isEmpty() ? NONE : new GateLimits(limits);
    }

    /** Only {@code allowed} may be used, without a count limit; every other playable gate is forbidden. */
    public static GateLimits only(GateType... allowed) {
        EnumMap<GateType, Integer> map = new EnumMap<>(GateType.class);
        PLAYABLE.forEach(type -> map.put(type, 0));
        for (GateType type : allowed) {
            map.remove(type);
        }
        return of(map);
    }

    public boolean isEmpty() {
        return limits.isEmpty();
    }

    /** The maximum number of {@code type} gates, or {@code null} if unlimited. */
    public Integer limit(GateType type) {
        return limits.get(type);
    }

    /** Whether {@code type} may be placed at all. */
    public boolean allows(GateType type) {
        Integer max = limits.get(type);
        return max == null || max > 0;
    }

    /** A copy of the entries, for editing. */
    public Map<GateType, Integer> asMap() {
        return limits.isEmpty() ? new EnumMap<>(GateType.class) : new EnumMap<>(limits);
    }

    /** How many more {@code type} gates fit next to {@code used}, or {@link Integer#MAX_VALUE} if unlimited. */
    public int remaining(GateType type, int used) {
        Integer max = limits.get(type);
        return max == null ? Integer.MAX_VALUE : Math.max(0, max - used);
    }

    /** Counts the gates of each type on the board. */
    public static Map<GateType, Integer> count(Circuit circuit) {
        EnumMap<GateType, Integer> counts = new EnumMap<>(GateType.class);
        for (Gate gate : circuit.gates()) {
            counts.merge(gate.type(), 1, Integer::sum);
        }
        return counts;
    }

    /** A message describing the first broken rule, or {@code null} if the board obeys every limit. */
    public String violation(Map<GateType, Integer> counts) {
        for (GateType type : PLAYABLE) {
            Integer max = limits.get(type);
            int used = counts.getOrDefault(type, 0);
            if (max != null && used > max) {
                return max == 0
                        ? type.displayName() + " gates are not allowed in this level."
                        : "Too many " + type.displayName() + " gates: " + used + " used, the limit is " + max + ".";
            }
        }
        return null;
    }

    /** One line per rule for players, e.g. {@code ["NAND only"]} or {@code ["OR: max 2", "XOR: not allowed"]}. */
    public List<String> describe() {
        if (limits.isEmpty()) {
            return List.of();
        }
        List<GateType> allowed = PLAYABLE.stream().filter(this::allows).toList();
        boolean onlyBans = limits.values().stream().allMatch(max -> max == 0);
        if (onlyBans && allowed.size() <= 3) {
            if (allowed.isEmpty()) {
                return List.of("No gates allowed: wire inputs straight to outputs.");
            }
            return List.of(String.join(", ", allowed.stream().map(GateType::displayName).toList()) + " only");
        }
        return PLAYABLE.stream()
                .filter(limits::containsKey)
                .map(type -> type.displayName() + ": " + (limits.get(type) == 0 ? "not allowed" : "max " + limits.get(type)))
                .toList();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof GateLimits that && limits.equals(that.limits);
    }

    @Override
    public int hashCode() {
        return limits.hashCode();
    }

    @Override
    public String toString() {
        return "GateLimits" + limits;
    }
}
