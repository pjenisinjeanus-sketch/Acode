package com.aeglen.aio.ai;

import java.util.Map;

/** A candidate with its final score (0..1) and the per-consideration breakdown for the overlay/logs. */
public record ScoredGoal(String goalId, double score, Map<String, Double> considerations) {

    public ScoredGoal {
        if (goalId == null || goalId.isBlank()) {
            throw new IllegalArgumentException("goalId required");
        }
        if (score < 0 || score > 1 || Double.isNaN(score)) {
            throw new IllegalArgumentException("score must be in [0,1]: " + score);
        }
        considerations = Map.copyOf(considerations);
    }
}
