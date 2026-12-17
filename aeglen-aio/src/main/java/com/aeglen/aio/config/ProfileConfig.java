package com.aeglen.aio.config;

import com.aeglen.aio.data.AccountMode;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Root of a saved profile. Each top-level component is one GUI tab in Stage 4:
 * tasks → Task Queue, goals → Skills/Goals, loadouts → Gear/Inventory, ai → AI Advisors,
 * humanization + breaks → Breaks &amp; Delays, overlay → Paint. Cross-references (task →
 * loadout, boss → task) are validated here so a loaded profile is always internally consistent.
 */
public record ProfileConfig(
        int schemaVersion,
        String profileName,
        String description,
        AccountConfig account,
        GoalConfig goals,
        List<TaskConfig> tasks,
        List<LoadoutConfig> loadouts,
        TraversalConfig traversal,
        AiAdvisorConfig ai,
        HumanizationConfig humanization,
        BreakConfig breaks,
        List<StopCondition> globalStopConditions,
        OverlayConfig overlay) {

    public static final int CURRENT_SCHEMA_VERSION = 1;

    public ProfileConfig {
        Checks.require(schemaVersion == CURRENT_SCHEMA_VERSION,
                "unsupported schemaVersion " + schemaVersion + " (expected " + CURRENT_SCHEMA_VERSION + ")");
        Checks.nonBlank(profileName, "profileName");
        Checks.nonNull(description, "description");
        Checks.nonNull(account, "account");
        Checks.nonNull(goals, "goals");
        tasks = Checks.list(tasks, "tasks");
        loadouts = Checks.list(loadouts, "loadouts");
        Checks.nonNull(traversal, "traversal");
        Checks.nonNull(ai, "ai");
        Checks.nonNull(humanization, "humanization");
        Checks.nonNull(breaks, "breaks");
        globalStopConditions = Checks.list(globalStopConditions, "globalStopConditions");
        Checks.nonNull(overlay, "overlay");

        Checks.unique(tasks, TaskConfig::id, "tasks");
        Checks.unique(loadouts, LoadoutConfig::id, "loadouts");
        Set<String> loadoutIds = new HashSet<>();
        loadouts.forEach(l -> loadoutIds.add(l.id()));
        Set<String> taskIds = new HashSet<>();
        for (TaskConfig t : tasks) {
            taskIds.add(t.id());
            Checks.require(loadoutIds.contains(t.loadoutId()), "task " + t.id() + " references unknown loadout " + t.loadoutId());
            if (t instanceof QuestTaskConfig q && account.mode() == AccountMode.STANDARD) {
                Checks.require(!q.buyRequirements() || account.mayBuyFromGe() || q.gatherRequirements(),
                        "quest task " + q.id() + " buys requirements but GE buying is disabled and gathering is off");
            }
        }
        for (BossGoal b : goals.bosses()) {
            Checks.require(taskIds.contains(b.taskId()), "boss goal " + b.bossId() + " references unknown task " + b.taskId());
            Optional<TaskConfig> task = tasks.stream().filter(t -> t.id().equals(b.taskId())).findFirst();
            Checks.require(task.isPresent() && task.get() instanceof CombatTaskConfig c && c.bossEncounter(),
                    "boss goal " + b.bossId() + " must reference a combat task with bossEncounter=true");
        }
    }

    public Optional<LoadoutConfig> loadout(String id) {
        return loadouts.stream().filter(l -> l.id().equals(id)).findFirst();
    }

    public Optional<TaskConfig> task(String id) {
        return tasks.stream().filter(t -> t.id().equals(id)).findFirst();
    }
}
