package com.aeglen.aio.ai;

/**
 * What an advisor itself returns. Timing, staleness and exception handling are added by
 * {@link AdvisorRegistry}, which turns this into a {@link ToolCallResult}.
 */
public sealed interface AgentAnswer<R extends Recommendation> permits AgentAnswer.Answer, AgentAnswer.Decline {

    record Answer<R extends Recommendation>(R recommendation, double confidence, String rationale) implements AgentAnswer<R> {
        public Answer {
            if (recommendation == null || rationale == null) {
                throw new IllegalArgumentException("recommendation and rationale required");
            }
            if (confidence < 0 || confidence > 1 || Double.isNaN(confidence)) {
                throw new IllegalArgumentException("confidence must be in [0,1]");
            }
        }
    }

    /** The advisor has no useful answer (no plan within bounds, insufficient data...). */
    record Decline<R extends Recommendation>(String reason) implements AgentAnswer<R> {
        public Decline {
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("reason required");
            }
        }
    }

    static <R extends Recommendation> AgentAnswer<R> answer(R recommendation, double confidence, String rationale) {
        return new Answer<>(recommendation, confidence, rationale);
    }

    static <R extends Recommendation> AgentAnswer<R> decline(String reason) {
        return new Decline<>(reason);
    }
}
