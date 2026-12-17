package com.aeglen.aio.ai;

import java.util.Map;
import java.util.Set;

/**
 * A plannable action. {@code preconditions} are minimum fact values; {@code effects} are
 * additive deltas (negative = consumed). Tags drive filtering before planning:
 * {@link #TAG_GE} actions are removed for ironman accounts or when GE buying is disabled.
 */
public record GoapAction(String id, String description, Map<String, Integer> preconditions, Map<String, Integer> effects, double cost, Set<String> tags) {

    public static final String TAG_GE = "ge";
    public static final String TAG_MEMBERS = "members";
    public static final String TAG_DANGEROUS = "dangerous";

    public GoapAction {
        if (id == null || id.isBlank() || description == null) {
            throw new IllegalArgumentException("id and description required");
        }
        if (!(cost > 0) || Double.isInfinite(cost)) {
            throw new IllegalArgumentException("cost must be finite and > 0 (zero-cost actions allow infinite plans): " + id);
        }
        preconditions = Map.copyOf(preconditions);
        effects = Map.copyOf(effects);
        tags = Set.copyOf(tags);
        if (effects.isEmpty()) {
            throw new IllegalArgumentException("action without effects can never progress a plan: " + id);
        }
    }

    public boolean applicable(WorldState state) {
        for (Map.Entry<String, Integer> e : preconditions.entrySet()) {
            if (state.value(e.getKey()) < e.getValue()) {
                return false;
            }
        }
        return true;
    }

    public boolean tagged(String tag) {
        return tags.contains(tag);
    }
}
