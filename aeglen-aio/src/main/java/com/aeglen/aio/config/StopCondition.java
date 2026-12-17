package com.aeglen.aio.config;

import com.aeglen.aio.data.Experience;
import com.aeglen.aio.data.SkillType;

import java.util.List;

/**
 * A stop condition. {@code skills} scopes LEVEL_REACHED (all listed skills must reach the
 * level) and XP_GAINED (sum over listed skills; empty = all skills). Must be empty for other
 * types. NONE must have threshold 0.
 */
public record StopCondition(StopConditionType type, long threshold, List<SkillType> skills) {

    public StopCondition {
        Checks.nonNull(type, "stopCondition.type");
        skills = Checks.list(skills, "stopCondition.skills");
        switch (type) {
            case NONE -> Checks.require(threshold == 0 && skills.isEmpty(), "NONE stop condition must have threshold 0 and no skills");
            case LEVEL_REACHED -> {
                Checks.range(threshold, 2, Experience.MAX_LEVEL, "LEVEL_REACHED threshold");
                Checks.require(!skills.isEmpty(), "LEVEL_REACHED requires at least one skill");
            }
            case XP_GAINED -> Checks.require(threshold > 0, "XP_GAINED threshold must be > 0");
            case RUNTIME_MINUTES, PROFIT_GAINED -> {
                Checks.require(threshold > 0, type + " threshold must be > 0");
                Checks.require(skills.isEmpty(), type + " must not list skills");
            }
        }
    }

    public static StopCondition none() {
        return new StopCondition(StopConditionType.NONE, 0, List.of());
    }
}
