package com.aeglen.aio.config;

/**
 * Risk scorer settings. For hardcore ironmen the effective escape threshold is
 * {@code escapeThreshold * hardcoreThresholdMultiplier} (multiplier ≤ 1 = escape earlier).
 */
public record RiskAdvisorConfig(boolean enabled, long budgetMicros, double escapeThreshold, double hardcoreThresholdMultiplier) {

    public RiskAdvisorConfig {
        Checks.range(budgetMicros, 1, 600_000, "ai.risk.budgetMicros");
        Checks.range(escapeThreshold, 0.05, 1.0, "ai.risk.escapeThreshold");
        Checks.range(hardcoreThresholdMultiplier, 0.1, 1.0, "ai.risk.hardcoreThresholdMultiplier");
    }
}
