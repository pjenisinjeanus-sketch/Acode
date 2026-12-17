package com.aeglen.aio.data;

/**
 * How much tick-precision an activity needs. Drives decision deadlines and staleness
 * tolerance: a boss mechanic decided on a 2-tick-old observation is a death; a tree choice
 * decided on a 10-tick-old observation is fine.
 */
public enum AttentionLevel {
    /** AFK-tolerant skilling. */
    LOW(250, 10),
    /** Ordinary combat, banking, traversal. */
    MEDIUM(60, 3),
    /** Bossing, escape, prayer flicking: decisions must be same-tick fresh. */
    HIGH(15, 1);

    private final long defaultDecisionBudgetMillis;
    private final int defaultMaxStaleTicks;

    AttentionLevel(long defaultDecisionBudgetMillis, int defaultMaxStaleTicks) {
        this.defaultDecisionBudgetMillis = defaultDecisionBudgetMillis;
        this.defaultMaxStaleTicks = defaultMaxStaleTicks;
    }

    public long defaultDecisionBudgetMillis() {
        return defaultDecisionBudgetMillis;
    }

    public int defaultMaxStaleTicks() {
        return defaultMaxStaleTicks;
    }
}
