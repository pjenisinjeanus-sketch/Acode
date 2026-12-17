package com.aeglen.aio.config;

/**
 * Work/break scheduling. Work and break lengths are drawn from their ranges each cycle.
 * {@code breakOnlyAtSafePoints} defers a due break until the active task is interruptible.
 * {@code maxDailyPlayMinutes} 0 = unlimited.
 */
public record BreakConfig(
        boolean enabled,
        IntRange workMinutes,
        IntRange breakMinutes,
        boolean logoutDuringBreaks,
        boolean breakOnlyAtSafePoints,
        int maxDailyPlayMinutes) {

    public BreakConfig {
        Checks.nonNull(workMinutes, "breaks.workMinutes");
        Checks.nonNull(breakMinutes, "breaks.breakMinutes");
        Checks.require(!enabled || workMinutes.min() >= 1 && breakMinutes.min() >= 1, "break and work ranges must be >= 1 minute when enabled");
        Checks.range(maxDailyPlayMinutes, 0, 24 * 60, "breaks.maxDailyPlayMinutes");
    }
}
