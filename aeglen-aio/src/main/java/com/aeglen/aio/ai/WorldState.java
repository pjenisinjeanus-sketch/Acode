package com.aeglen.aio.ai;

import java.util.HashMap;
import java.util.Map;

/**
 * GOAP world state: integer facts such as {@code "item:1511"} (log count),
 * {@code "level:WOODCUTTING"} or {@code "quest:COOKS_ASSISTANT"} (0/1). Immutable.
 */
public record WorldState(Map<String, Integer> facts) {

    public static final WorldState EMPTY = new WorldState(Map.of());

    public WorldState {
        facts = Map.copyOf(facts);
        for (Map.Entry<String, Integer> e : facts.entrySet()) {
            if (e.getValue() < 0) {
                throw new IllegalArgumentException("fact values must be >= 0: " + e.getKey());
            }
        }
    }

    public int value(String fact) {
        return facts.getOrDefault(fact, 0);
    }

    /** True when every fact in {@code goal} is met or exceeded here. */
    public boolean satisfies(WorldState goal) {
        for (Map.Entry<String, Integer> e : goal.facts.entrySet()) {
            if (value(e.getKey()) < e.getValue()) {
                return false;
            }
        }
        return true;
    }

    /** Applies additive deltas, clamping at zero (consuming more than owned yields zero). */
    public WorldState apply(Map<String, Integer> deltas) {
        Map<String, Integer> next = new HashMap<>(facts);
        for (Map.Entry<String, Integer> e : deltas.entrySet()) {
            next.put(e.getKey(), Math.max(0, next.getOrDefault(e.getKey(), 0) + e.getValue()));
        }
        return new WorldState(next);
    }

    /** Sum of unmet goal amounts; an admissible A* heuristic when every action moves one unit. */
    public int distanceTo(WorldState goal) {
        int d = 0;
        for (Map.Entry<String, Integer> e : goal.facts.entrySet()) {
            d += Math.max(0, e.getValue() - value(e.getKey()));
        }
        return d;
    }
}
