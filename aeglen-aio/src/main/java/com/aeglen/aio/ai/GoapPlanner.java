package com.aeglen.aio.ai;

/**
 * Bounded goal-oriented action planner. Must decline (not loop) when no plan exists within
 * {@code maxDepth}/{@code maxNodes}.
 */
public interface GoapPlanner extends DecisionAgent<ToolArguments.GoapArgs, Recommendation.ActionPlan> {

    @Override
    default AdvisorKind kind() {
        return AdvisorKind.GOAP;
    }

    @Override
    default Class<ToolArguments.GoapArgs> argumentType() {
        return ToolArguments.GoapArgs.class;
    }

    @Override
    default Class<Recommendation.ActionPlan> recommendationType() {
        return Recommendation.ActionPlan.class;
    }
}
