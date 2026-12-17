package com.aeglen.aio.config;

/**
 * Humanization. {@code seed} 0 means "derive a fresh seed at start" (logged so a run can be
 * replayed); any other value makes the whole session reproducible in simulation.
 */
public record HumanizationConfig(
        long seed,
        GaussianDelayConfig actionDelay,
        GaussianDelayConfig reactionDelay,
        NudgeConfig cameraNudge,
        NudgeConfig mouseNudge,
        boolean fatigueEnabled,
        int fatigueMaxSlowdownPercent,
        double microBreakChancePerHour) {

    public HumanizationConfig {
        Checks.nonNull(actionDelay, "humanization.actionDelay");
        Checks.nonNull(reactionDelay, "humanization.reactionDelay");
        Checks.nonNull(cameraNudge, "humanization.cameraNudge");
        Checks.nonNull(mouseNudge, "humanization.mouseNudge");
        Checks.range(fatigueMaxSlowdownPercent, 0, 100, "humanization.fatigueMaxSlowdownPercent");
        Checks.range(microBreakChancePerHour, 0.0, 60.0, "humanization.microBreakChancePerHour");
    }
}
