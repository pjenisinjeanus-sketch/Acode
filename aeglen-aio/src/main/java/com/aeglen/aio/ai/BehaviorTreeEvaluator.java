package com.aeglen.aio.ai;

/** Ticks a named behavior tree against an observation and returns the chosen leaf action. */
public interface BehaviorTreeEvaluator extends DecisionAgent<ToolArguments.BehaviorArgs, Recommendation.ActionRecommendation> {

    @Override
    default AdvisorKind kind() {
        return AdvisorKind.BEHAVIOR_TREE;
    }

    @Override
    default Class<ToolArguments.BehaviorArgs> argumentType() {
        return ToolArguments.BehaviorArgs.class;
    }

    @Override
    default Class<Recommendation.ActionRecommendation> recommendationType() {
        return Recommendation.ActionRecommendation.class;
    }
}
