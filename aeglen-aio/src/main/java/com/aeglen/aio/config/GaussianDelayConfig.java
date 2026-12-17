package com.aeglen.aio.config;

/** Truncated normal distribution parameters for a delay, in milliseconds. */
public record GaussianDelayConfig(long meanMillis, long stdDevMillis, long minMillis, long maxMillis) {

    public GaussianDelayConfig {
        Checks.require(minMillis >= 0, "delay.minMillis must be >= 0");
        Checks.require(stdDevMillis >= 0, "delay.stdDevMillis must be >= 0");
        Checks.require(minMillis <= meanMillis && meanMillis <= maxMillis, "delay must satisfy min <= mean <= max");
        Checks.require(maxMillis <= 60_000, "delay.maxMillis must be <= 60000");
    }
}
