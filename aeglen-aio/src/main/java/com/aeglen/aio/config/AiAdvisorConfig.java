package com.aeglen.aio.config;

/** Per-advisor settings for the runtime decision layer. */
public record AiAdvisorConfig(
        UtilityAdvisorConfig utility,
        GoapAdvisorConfig goap,
        BehaviorTreeAdvisorConfig behaviorTree,
        RiskAdvisorConfig risk,
        LlmAdvisorConfig llm) {

    public AiAdvisorConfig {
        Checks.nonNull(utility, "ai.utility");
        Checks.nonNull(goap, "ai.goap");
        Checks.nonNull(behaviorTree, "ai.behaviorTree");
        Checks.nonNull(risk, "ai.risk");
        Checks.nonNull(llm, "ai.llm");
    }
}
