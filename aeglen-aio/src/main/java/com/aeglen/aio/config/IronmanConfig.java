package com.aeglen.aio.config;

/**
 * Ironman prerequisite gathering. {@code maxObtainAttempts} is the failure-ledger cap after
 * which an item is declared unobtainable; {@code skipUnobtainableTasks} then drops dependent
 * tasks instead of stopping the script.
 */
public record IronmanConfig(boolean autoGatherPrerequisites, int maxGatherPlanDepth, int maxObtainAttempts, boolean skipUnobtainableTasks) {

    public IronmanConfig {
        Checks.range(maxGatherPlanDepth, 1, 32, "ironman.maxGatherPlanDepth");
        Checks.range(maxObtainAttempts, 1, 50, "ironman.maxObtainAttempts");
    }
}
