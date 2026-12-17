package com.aeglen.aio.ai;

import com.aeglen.aio.data.EscapeAction;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Typed advisor outputs. Advisors <em>recommend</em>; only tasks and deterministic rules
 * <em>act</em>. Sealed so consumers switch exhaustively.
 */
public sealed interface Recommendation
        permits Recommendation.GoalRanking, Recommendation.ActionPlan, Recommendation.RiskAssessment,
        Recommendation.ActionRecommendation, Recommendation.ChatReply {

    /** Short line for the overlay's "AI Decision" field. */
    String summary();

    /** Utility output: candidates sorted by descending score. */
    record GoalRanking(List<ScoredGoal> ranked) implements Recommendation {
        public GoalRanking {
            ranked = ranked.stream().sorted(Comparator.comparingDouble(ScoredGoal::score).reversed()).toList();
        }

        public Optional<ScoredGoal> best() {
            return ranked.isEmpty() || ranked.get(0).score() == 0.0 ? Optional.empty() : Optional.of(ranked.get(0));
        }

        @Override
        public String summary() {
            return best().map(g -> "Goal " + g.goalId() + String.format(" (%.2f)", g.score())).orElse("No viable goal");
        }
    }

    /** One step of a GOAP plan. */
    record PlannedStep(String actionId, String description, Map<String, Integer> effects) {
        public PlannedStep {
            if (actionId == null || description == null) {
                throw new IllegalArgumentException("actionId and description required");
            }
            effects = Map.copyOf(effects);
        }
    }

    /** GOAP output. Empty steps means the goal is already satisfied. */
    record ActionPlan(String goalId, List<PlannedStep> steps, double totalCost) implements Recommendation {
        public ActionPlan {
            if (goalId == null || totalCost < 0) {
                throw new IllegalArgumentException("goalId required and totalCost >= 0");
            }
            steps = List.copyOf(steps);
        }

        @Override
        public String summary() {
            return steps.isEmpty() ? "Goal " + goalId + " satisfied" : "Plan " + goalId + ": " + steps.size() + " steps, next " + steps.get(0).actionId();
        }
    }

    /** Risk output: continuous score, bucket, reasons and the advised escape. */
    record RiskAssessment(RiskLevel level, double score, List<String> threats, EscapeAction recommendedAction) implements Recommendation {
        public RiskAssessment {
            if (level == null || recommendedAction == null) {
                throw new IllegalArgumentException("level and recommendedAction required");
            }
            if (RiskLevel.fromScore(score) != level) {
                throw new IllegalArgumentException("level " + level + " inconsistent with score " + score);
            }
            threats = List.copyOf(threats);
        }

        @Override
        public String summary() {
            return String.format("Risk %s (%.2f) -> %s", level, score, recommendedAction);
        }
    }

    /**
     * A concrete next action from a behavior tree or recovery advisor. {@code action} must
     * be validated against the consumer's whitelist before execution.
     */
    record ActionRecommendation(String action, Map<String, String> parameters) implements Recommendation {
        public ActionRecommendation {
            if (action == null || action.isBlank()) {
                throw new IllegalArgumentException("action required");
            }
            parameters = Map.copyOf(parameters);
        }

        @Override
        public String summary() {
            return parameters.isEmpty() ? action : action + " " + parameters;
        }
    }

    /** Chat output. {@code reply} false means "stay silent", which is usually right. */
    record ChatReply(boolean reply, String text, int typingDelayTicks) implements Recommendation {
        public ChatReply {
            if (text == null || typingDelayTicks < 0) {
                throw new IllegalArgumentException("text required and typingDelayTicks >= 0");
            }
            if (reply && (text.isBlank() || text.length() > 80)) {
                throw new IllegalArgumentException("reply text must be 1..80 chars");
            }
        }

        @Override
        public String summary() {
            return reply ? "Chat reply queued" : "Chat ignored";
        }
    }
}
