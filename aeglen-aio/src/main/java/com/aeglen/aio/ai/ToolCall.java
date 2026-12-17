package com.aeglen.aio.ai;

import java.time.Duration;

/**
 * A structured request to an advisor. {@code budget} is the caller's hard deadline; the
 * effective deadline is the smaller of this and the advisor's own budget. Answers older than
 * {@code maxStaleTicks} (or from another decision epoch) are rejected as stale.
 */
public record ToolCall<A extends ToolArguments>(String callId, AdvisorKind kind, Observation observation, A arguments, Duration budget, int maxStaleTicks) {

    public ToolCall {
        if (callId == null || callId.isBlank() || kind == null || observation == null || arguments == null || budget == null) {
            throw new IllegalArgumentException("all fields required");
        }
        if (budget.isNegative() || budget.isZero()) {
            throw new IllegalArgumentException("budget must be positive");
        }
        if (maxStaleTicks < 0) {
            throw new IllegalArgumentException("maxStaleTicks must be >= 0");
        }
    }
}
