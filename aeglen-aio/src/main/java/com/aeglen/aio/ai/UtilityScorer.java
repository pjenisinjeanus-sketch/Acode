package com.aeglen.aio.ai;

/** Scores competing goals (skill vs. profit vs. quest vs. break) on [0,1]. */
public interface UtilityScorer extends DecisionAgent<ToolArguments.UtilityArgs, Recommendation.GoalRanking> {

    @Override
    default AdvisorKind kind() {
        return AdvisorKind.UTILITY;
    }

    @Override
    default Class<ToolArguments.UtilityArgs> argumentType() {
        return ToolArguments.UtilityArgs.class;
    }

    @Override
    default Class<Recommendation.GoalRanking> recommendationType() {
        return Recommendation.GoalRanking.class;
    }
}
