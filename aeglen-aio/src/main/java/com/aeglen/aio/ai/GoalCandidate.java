package com.aeglen.aio.ai;

import java.util.Map;

/**
 * One option the utility scorer may pick: a task id plus the features it is judged on
 * (e.g. {@code levelGap}, {@code gpPerHour}, {@code supplyCoverage}). Infeasible candidates
 * are passed so the ranking can explain why they lost, but must score zero.
 */
public record GoalCandidate(String goalId, String displayName, Map<String, Double> features, boolean feasible, String infeasibleReason) {

    public GoalCandidate {
        if (goalId == null || goalId.isBlank() || displayName == null || infeasibleReason == null) {
            throw new IllegalArgumentException("goalId, displayName and infeasibleReason (\"\" if feasible) required");
        }
        features = Map.copyOf(features);
    }

    public static GoalCandidate feasible(String goalId, String displayName, Map<String, Double> features) {
        return new GoalCandidate(goalId, displayName, features, true, "");
    }

    public static GoalCandidate infeasible(String goalId, String displayName, String reason) {
        return new GoalCandidate(goalId, displayName, Map.of(), false, reason);
    }
}
