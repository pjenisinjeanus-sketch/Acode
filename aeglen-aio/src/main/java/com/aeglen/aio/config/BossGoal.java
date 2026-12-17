package com.aeglen.aio.config;

/** A boss to farm until {@code targetKillCount}; {@code taskId} names the combat task that fights it. */
public record BossGoal(String bossId, boolean enabled, int targetKillCount, int priority, String taskId) {

    public BossGoal {
        Checks.nonBlank(bossId, "bossGoal.bossId");
        Checks.require(targetKillCount > 0, "bossGoal.targetKillCount must be > 0");
        Checks.range(priority, 0, 100, "bossGoal.priority");
        Checks.nonBlank(taskId, "bossGoal.taskId");
    }
}
