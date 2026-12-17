package com.aeglen.aio.config;

import java.util.Map;

/**
 * Utility AI settings. {@code weights} map consideration names (e.g. {@code levelGap},
 * {@code gpPerHour}) to weights in [0,1]. {@code switchHysteresis} is the score margin a new
 * goal must beat the current one by, preventing rapid flip-flopping between goals.
 */
public record UtilityAdvisorConfig(boolean enabled, long budgetMicros, int reevaluateEveryTicks, double switchHysteresis, Map<String, Double> weights) {

    public UtilityAdvisorConfig {
        Checks.range(budgetMicros, 1, 600_000, "ai.utility.budgetMicros");
        Checks.range(reevaluateEveryTicks, 1, 10_000, "ai.utility.reevaluateEveryTicks");
        Checks.range(switchHysteresis, 0.0, 0.5, "ai.utility.switchHysteresis");
        weights = Checks.map(weights, "ai.utility.weights");
        for (Map.Entry<String, Double> e : weights.entrySet()) {
            Checks.range(e.getValue(), 0.0, 1.0, "ai.utility.weights." + e.getKey());
        }
        Checks.require(!enabled || !weights.isEmpty(), "ai.utility.weights required when enabled");
    }
}
