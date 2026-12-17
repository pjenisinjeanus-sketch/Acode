package com.aeglen.aio.config;

/** A quest to complete; {@code questId} matches a Stage 3 quest module id. */
public record QuestGoal(String questId, boolean enabled, int priority) {

    public QuestGoal {
        Checks.nonBlank(questId, "questGoal.questId");
        Checks.range(priority, 0, 100, "questGoal.priority");
    }
}
