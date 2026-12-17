package com.aeglen.aio.config;

import com.aeglen.aio.data.AttentionLevel;

/**
 * Latency guardrails. A decision older than {@code maxStaleTicks} or slower than
 * {@code maxDecisionLatencyMillis} is discarded; {@code maxMissedTicksBeforeAbort} consecutive
 * missed ticks during a HIGH-attention encounter trigger the escape path.
 */
public record TickGuardConfig(AttentionLevel attention, long maxDecisionLatencyMillis, int maxStaleTicks, int maxMissedTicksBeforeAbort) {

    public TickGuardConfig {
        Checks.nonNull(attention, "tickGuard.attention");
        Checks.range(maxDecisionLatencyMillis, 1, 600, "tickGuard.maxDecisionLatencyMillis");
        Checks.range(maxStaleTicks, 0, 50, "tickGuard.maxStaleTicks");
        Checks.range(maxMissedTicksBeforeAbort, 1, 100, "tickGuard.maxMissedTicksBeforeAbort");
    }

    public static TickGuardConfig defaultsFor(AttentionLevel level) {
        return new TickGuardConfig(level, level.defaultDecisionBudgetMillis(), level.defaultMaxStaleTicks(), level == AttentionLevel.HIGH ? 2 : 5);
    }
}
