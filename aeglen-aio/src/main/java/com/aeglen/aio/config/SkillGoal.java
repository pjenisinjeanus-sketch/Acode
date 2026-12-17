package com.aeglen.aio.config;

import com.aeglen.aio.data.Experience;
import com.aeglen.aio.data.SkillType;

/** Per-skill target. Higher {@code priority} wins under PRIORITY_ORDER. */
public record SkillGoal(SkillType skill, boolean enabled, int targetLevel, int priority) {

    public SkillGoal {
        Checks.nonNull(skill, "skillGoal.skill");
        Checks.range(targetLevel, 1, Experience.MAX_LEVEL, "skillGoal.targetLevel");
        Checks.range(priority, 0, 100, "skillGoal.priority");
    }
}
