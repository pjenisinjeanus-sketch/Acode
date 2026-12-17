package com.aeglen.aio.config;

import com.aeglen.aio.data.AttentionLevel;

import java.util.List;

/**
 * Quest/progression task. Requirement acquisition follows the account mode: GE for standard
 * accounts when {@code buyRequirements} and GE buying are enabled; GOAP gathering for
 * ironmen when {@code gatherRequirements} and ironman auto-gather are enabled.
 */
public record QuestTaskConfig(
        String id,
        boolean enabled,
        int priority,
        String questId,
        boolean gatherRequirements,
        boolean buyRequirements,
        String loadoutId,
        AttentionLevel attention,
        List<StopCondition> stopConditions) implements TaskConfig {

    public QuestTaskConfig {
        Checks.nonBlank(id, "task.id");
        Checks.range(priority, 0, 100, id + ".priority");
        Checks.nonBlank(questId, id + ".questId");
        Checks.nonBlank(loadoutId, id + ".loadoutId");
        Checks.nonNull(attention, id + ".attention");
        stopConditions = Checks.list(stopConditions, id + ".stopConditions");
    }
}
