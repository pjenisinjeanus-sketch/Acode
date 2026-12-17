package com.aeglen.aio.config;

/** Behavior tree evaluator settings; tree ids name Stage 2/3 tree definitions. */
public record BehaviorTreeAdvisorConfig(boolean enabled, long budgetMicros, String combatTreeId, String bossTreeId) {

    public BehaviorTreeAdvisorConfig {
        Checks.range(budgetMicros, 1, 600_000, "ai.behaviorTree.budgetMicros");
        Checks.nonBlank(combatTreeId, "ai.behaviorTree.combatTreeId");
        Checks.nonBlank(bossTreeId, "ai.behaviorTree.bossTreeId");
    }
}
