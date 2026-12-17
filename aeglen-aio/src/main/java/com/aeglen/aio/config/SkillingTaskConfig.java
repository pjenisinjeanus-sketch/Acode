package com.aeglen.aio.config;

import com.aeglen.aio.data.Area;
import com.aeglen.aio.data.AttentionLevel;
import com.aeglen.aio.data.Experience;
import com.aeglen.aio.data.SkillType;

import java.util.List;

/** Reusable gather/process → bank/drop task definition, for any skill. */
public record SkillingTaskConfig(
        String id,
        boolean enabled,
        int priority,
        SkillType skill,
        List<String> resourceNames,
        List<Integer> resourceObjectIds,
        String interactAction,
        List<Integer> productItemIds,
        List<Integer> toolItemIds,
        int minimumLevel,
        Area workArea,
        Area bankArea,
        InventoryMode inventoryMode,
        List<Integer> keepItemIds,
        String loadoutId,
        AttentionLevel attention,
        List<StopCondition> stopConditions) implements TaskConfig {

    public SkillingTaskConfig {
        Checks.nonBlank(id, "task.id");
        Checks.range(priority, 0, 100, id + ".priority");
        Checks.nonNull(skill, id + ".skill");
        resourceNames = Checks.list(resourceNames, id + ".resourceNames");
        resourceObjectIds = Checks.list(resourceObjectIds, id + ".resourceObjectIds");
        Checks.require(!resourceNames.isEmpty() || !resourceObjectIds.isEmpty(), id + " needs resourceNames or resourceObjectIds");
        Checks.nonBlank(interactAction, id + ".interactAction");
        productItemIds = Checks.list(productItemIds, id + ".productItemIds");
        Checks.require(!productItemIds.isEmpty(), id + ".productItemIds must not be empty");
        toolItemIds = Checks.list(toolItemIds, id + ".toolItemIds");
        Checks.range(minimumLevel, 1, Experience.MAX_LEVEL, id + ".minimumLevel");
        Checks.nonNull(workArea, id + ".workArea");
        Checks.nonNull(bankArea, id + ".bankArea");
        Checks.nonNull(inventoryMode, id + ".inventoryMode");
        keepItemIds = Checks.list(keepItemIds, id + ".keepItemIds");
        Checks.nonBlank(loadoutId, id + ".loadoutId");
        Checks.nonNull(attention, id + ".attention");
        stopConditions = Checks.list(stopConditions, id + ".stopConditions");
    }
}
