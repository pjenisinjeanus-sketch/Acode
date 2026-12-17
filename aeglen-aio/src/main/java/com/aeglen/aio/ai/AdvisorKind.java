package com.aeglen.aio.ai;

/** The tool name space: one registered advisor per kind. */
public enum AdvisorKind {
    UTILITY(DecisionTier.LIGHTWEIGHT_AI, false),
    GOAP(DecisionTier.LIGHTWEIGHT_AI, false),
    BEHAVIOR_TREE(DecisionTier.LIGHTWEIGHT_AI, false),
    RISK(DecisionTier.LIGHTWEIGHT_AI, false),
    CHAT_RESPONSE(DecisionTier.ASYNC_LLM, true),
    STUCK_RECOVERY(DecisionTier.ASYNC_LLM, true);

    private final DecisionTier tier;
    private final boolean async;

    AdvisorKind(DecisionTier tier, boolean async) {
        this.tier = tier;
        this.async = async;
    }

    public DecisionTier tier() {
        return tier;
    }

    /** Async kinds must be registered as {@link AsyncAdvisor}s and never called on the tick thread. */
    public boolean async() {
        return async;
    }
}
