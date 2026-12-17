package com.aeglen.aio.config;

/** GOAP planner bounds; both limits guarantee termination on unreachable goals. */
public record GoapAdvisorConfig(boolean enabled, long budgetMicros, int maxPlanDepth, int maxNodesExpanded) {

    public GoapAdvisorConfig {
        Checks.range(budgetMicros, 1, 600_000, "ai.goap.budgetMicros");
        Checks.range(maxPlanDepth, 1, 64, "ai.goap.maxPlanDepth");
        Checks.range(maxNodesExpanded, 1, 1_000_000, "ai.goap.maxNodesExpanded");
    }
}
