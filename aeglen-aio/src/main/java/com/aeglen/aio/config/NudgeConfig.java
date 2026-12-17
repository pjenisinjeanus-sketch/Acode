package com.aeglen.aio.config;

/** Idle camera/mouse movement hooks. */
public record NudgeConfig(boolean enabled, double chancePerMinute, int maxMagnitude) {

    public NudgeConfig {
        Checks.range(chancePerMinute, 0.0, 60.0, "nudge.chancePerMinute");
        Checks.range(maxMagnitude, 0, 2048, "nudge.maxMagnitude");
    }
}
