package com.aeglen.aio.config;

import java.util.List;

/** The goal and skill selection engine's settings. */
public record GoalConfig(
        SkillSelectionStrategy selectionStrategy,
        boolean preferNonMaxed,
        LevelGoalMode levelGoalMode,
        int overlevelAllowance,
        int rotationIntervalMinutes,
        List<SkillGoal> skills,
        List<QuestGoal> quests,
        List<BossGoal> bosses) {

    public GoalConfig {
        Checks.nonNull(selectionStrategy, "goals.selectionStrategy");
        Checks.nonNull(levelGoalMode, "goals.levelGoalMode");
        Checks.range(overlevelAllowance, 0, 98, "goals.overlevelAllowance");
        Checks.require(levelGoalMode == LevelGoalMode.SOFT_OVERLEVEL || overlevelAllowance == 0,
                "goals.overlevelAllowance must be 0 in STRICT mode");
        Checks.range(rotationIntervalMinutes, 1, 24 * 60, "goals.rotationIntervalMinutes");
        skills = Checks.list(skills, "goals.skills");
        quests = Checks.list(quests, "goals.quests");
        bosses = Checks.list(bosses, "goals.bosses");
        Checks.unique(skills, SkillGoal::skill, "goals.skills");
        Checks.unique(quests, QuestGoal::questId, "goals.quests");
        Checks.unique(bosses, BossGoal::bossId, "goals.bosses");
    }
}
