package com.aeglen.aio.ai;

/** Continuous threat estimate feeding the deterministic escape rules. */
public interface RiskEvaluator extends DecisionAgent<ToolArguments.RiskArgs, Recommendation.RiskAssessment> {

    @Override
    default AdvisorKind kind() {
        return AdvisorKind.RISK;
    }

    @Override
    default Class<ToolArguments.RiskArgs> argumentType() {
        return ToolArguments.RiskArgs.class;
    }

    @Override
    default Class<Recommendation.RiskAssessment> recommendationType() {
        return Recommendation.RiskAssessment.class;
    }
}
