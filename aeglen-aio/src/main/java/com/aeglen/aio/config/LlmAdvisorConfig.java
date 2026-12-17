package com.aeglen.aio.config;

/**
 * Optional out-of-band LLM advisor. {@code endpointId} names a connection configured outside
 * the profile (credentials never live in profiles). Disabled by default in shipped profiles.
 */
public record LlmAdvisorConfig(
        boolean enabled,
        boolean chatResponsesEnabled,
        boolean stuckRecoveryEnabled,
        String endpointId,
        long timeoutMillis,
        int maxCallsPerHour,
        int stuckTicksBeforeEscalation,
        String persona) {

    public LlmAdvisorConfig {
        Checks.nonNull(endpointId, "ai.llm.endpointId");
        Checks.require(!enabled || !endpointId.isBlank(), "ai.llm.endpointId required when enabled");
        Checks.range(timeoutMillis, 100, 60_000, "ai.llm.timeoutMillis");
        Checks.range(maxCallsPerHour, 1, 1_000, "ai.llm.maxCallsPerHour");
        Checks.range(stuckTicksBeforeEscalation, 10, 100_000, "ai.llm.stuckTicksBeforeEscalation");
        Checks.nonNull(persona, "ai.llm.persona");
        Checks.require(enabled || !chatResponsesEnabled && !stuckRecoveryEnabled,
                "ai.llm features cannot be enabled while ai.llm.enabled is false");
    }
}
