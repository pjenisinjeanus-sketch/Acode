package com.aeglen.aio.config;

import com.aeglen.aio.data.AttentionLevel;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.List;

/**
 * One entry of the task queue. The JSON {@code "type"} discriminator selects the record;
 * every other JSON key maps 1:1 to a record component.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = SkillingTaskConfig.class, name = "SKILLING"),
        @JsonSubTypes.Type(value = CombatTaskConfig.class, name = "COMBAT"),
        @JsonSubTypes.Type(value = QuestTaskConfig.class, name = "QUEST")
})
public sealed interface TaskConfig permits SkillingTaskConfig, CombatTaskConfig, QuestTaskConfig {

    String id();

    boolean enabled();

    int priority();

    String loadoutId();

    AttentionLevel attention();

    List<StopCondition> stopConditions();
}
