package com.aeglen.aio.config;

import com.aeglen.aio.data.Area;
import com.aeglen.aio.data.AttentionLevel;
import com.aeglen.aio.data.SkillType;
import com.aeglen.aio.data.WorldPoint;

import java.util.List;

/**
 * Combat or boss task. {@code safeSpot} is always present in JSON (for schema stability) and
 * only used when {@code useSafeSpot} is true, in which case it must lie inside the combat area.
 */
public record CombatTaskConfig(
        String id,
        boolean enabled,
        int priority,
        boolean bossEncounter,
        List<Integer> npcIds,
        List<String> npcNames,
        Area combatArea,
        Area bankArea,
        boolean useSafeSpot,
        WorldPoint safeSpot,
        SkillType trainingStyle,
        FoodConfig food,
        PrayerConfig prayer,
        LootConfig loot,
        EscapeConfig escape,
        TickGuardConfig tickGuard,
        String loadoutId,
        AttentionLevel attention,
        List<StopCondition> stopConditions) implements TaskConfig {

    public CombatTaskConfig {
        Checks.nonBlank(id, "task.id");
        Checks.range(priority, 0, 100, id + ".priority");
        npcIds = Checks.list(npcIds, id + ".npcIds");
        npcNames = Checks.list(npcNames, id + ".npcNames");
        Checks.require(!npcIds.isEmpty() || !npcNames.isEmpty(), id + " needs npcIds or npcNames");
        Checks.nonNull(combatArea, id + ".combatArea");
        Checks.nonNull(bankArea, id + ".bankArea");
        Checks.nonNull(safeSpot, id + ".safeSpot");
        Checks.require(!useSafeSpot || combatArea.contains(safeSpot), id + ".safeSpot must be inside combatArea");
        Checks.nonNull(trainingStyle, id + ".trainingStyle");
        Checks.require(trainingStyle.combat() && trainingStyle != SkillType.HITPOINTS && trainingStyle != SkillType.PRAYER,
                id + ".trainingStyle must be ATTACK, STRENGTH, DEFENCE, RANGED or MAGIC");
        Checks.nonNull(food, id + ".food");
        Checks.nonNull(prayer, id + ".prayer");
        Checks.nonNull(loot, id + ".loot");
        Checks.nonNull(escape, id + ".escape");
        Checks.nonNull(tickGuard, id + ".tickGuard");
        Checks.nonBlank(loadoutId, id + ".loadoutId");
        Checks.nonNull(attention, id + ".attention");
        Checks.require(attention == tickGuard.attention(), id + ".attention must equal tickGuard.attention");
        Checks.require(!bossEncounter || attention == AttentionLevel.HIGH, id + ": boss encounters require HIGH attention");
        Checks.require(!bossEncounter || escape.enabled(), id + ": boss encounters require escape to be enabled");
        stopConditions = Checks.list(stopConditions, id + ".stopConditions");
    }
}
