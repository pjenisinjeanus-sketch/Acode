package com.aeglen.aio.config;

/** How the goal engine picks the next skill. */
public enum SkillSelectionStrategy {
    /** Highest {@code priority} first. */
    PRIORITY_ORDER,
    /** Lowest current level first (rolls non-maxed skills upward together). */
    ROLLING_LOWEST_LEVEL,
    /** Cycle enabled skills every {@code rotationIntervalMinutes}. */
    ROUND_ROBIN,
    /** Delegate to the utility advisor's weighted scoring. */
    UTILITY_AI
}
