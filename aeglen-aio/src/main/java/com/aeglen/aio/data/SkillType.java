package com.aeglen.aio.data;

/**
 * Every trainable skill. Ordering matches the in-game skill guide so profiles and
 * overlays can present skills in a familiar order.
 */
public enum SkillType {
    ATTACK("Attack", true, false, SkillCategory.COMBAT),
    HITPOINTS("Hitpoints", true, false, SkillCategory.COMBAT),
    MINING("Mining", false, false, SkillCategory.GATHERING),
    STRENGTH("Strength", true, false, SkillCategory.COMBAT),
    AGILITY("Agility", false, true, SkillCategory.SUPPORT),
    SMITHING("Smithing", false, false, SkillCategory.PRODUCTION),
    DEFENCE("Defence", true, false, SkillCategory.COMBAT),
    HERBLORE("Herblore", false, true, SkillCategory.PRODUCTION),
    FISHING("Fishing", false, false, SkillCategory.GATHERING),
    RANGED("Ranged", true, false, SkillCategory.COMBAT),
    THIEVING("Thieving", false, true, SkillCategory.SUPPORT),
    COOKING("Cooking", false, false, SkillCategory.PRODUCTION),
    PRAYER("Prayer", true, false, SkillCategory.COMBAT),
    CRAFTING("Crafting", false, false, SkillCategory.PRODUCTION),
    FIREMAKING("Firemaking", false, false, SkillCategory.PRODUCTION),
    MAGIC("Magic", true, false, SkillCategory.COMBAT),
    FLETCHING("Fletching", false, true, SkillCategory.PRODUCTION),
    WOODCUTTING("Woodcutting", false, false, SkillCategory.GATHERING),
    RUNECRAFT("Runecraft", false, false, SkillCategory.PRODUCTION),
    SLAYER("Slayer", false, true, SkillCategory.SUPPORT),
    FARMING("Farming", false, true, SkillCategory.GATHERING),
    CONSTRUCTION("Construction", false, true, SkillCategory.PRODUCTION),
    HUNTER("Hunter", false, true, SkillCategory.GATHERING);

    /** Logical grouping used by goal selection and the GUI. */
    public enum SkillCategory { COMBAT, GATHERING, PRODUCTION, SUPPORT }

    private final String displayName;
    private final boolean combat;
    private final boolean membersOnly;
    private final SkillCategory category;

    SkillType(String displayName, boolean combat, boolean membersOnly, SkillCategory category) {
        this.displayName = displayName;
        this.combat = combat;
        this.membersOnly = membersOnly;
        this.category = category;
    }

    public String displayName() {
        return displayName;
    }

    public boolean combat() {
        return combat;
    }

    public boolean membersOnly() {
        return membersOnly;
    }

    public SkillCategory category() {
        return category;
    }

    /** Level a fresh account starts at (Hitpoints starts at 10, all others at 1). */
    public int startingLevel() {
        return this == HITPOINTS ? 10 : 1;
    }

    /** True when the skill can receive XP from melee combat styles. */
    public boolean meleeStyle() {
        return this == ATTACK || this == STRENGTH || this == DEFENCE;
    }
}
