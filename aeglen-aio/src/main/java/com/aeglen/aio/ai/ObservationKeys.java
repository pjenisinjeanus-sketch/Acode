package com.aeglen.aio.ai;

/**
 * Canonical feature names for {@link Observation}. Advisors and observation builders share
 * these constants so a renamed feature is a compile error, not a silently-zero input.
 */
public final class ObservationKeys {

    private ObservationKeys() {
    }

    // numeric, normalised where noted
    public static final String HP_RATIO = "player.hpRatio";                 // 0..1
    public static final String PRAYER_RATIO = "player.prayerRatio";         // 0..1
    public static final String RUN_ENERGY = "player.runEnergy";             // 0..100
    public static final String FREE_SLOTS = "inventory.freeSlots";          // 0..28
    public static final String FOOD_COUNT = "inventory.foodCount";
    public static final String PRAYER_DOSES = "inventory.prayerDoses";
    public static final String TARGET_HP_RATIO = "combat.targetHpRatio";    // 0..1
    public static final String INCOMING_DPS = "combat.incomingDamagePerTick";
    public static final String MAX_INCOMING_HIT = "combat.maxIncomingHit";
    public static final String ATTACKERS = "combat.attackerCount";
    public static final String DISTANCE_TO_SAFESPOT = "combat.distanceToSafespot";
    public static final String NEARBY_PLAYERS = "world.nearbyPlayers";
    public static final String TICKS_SINCE_XP = "progress.ticksSinceXpDrop";
    public static final String TICKS_SINCE_MOVE = "progress.ticksSinceMovement";
    public static final String XP_PER_HOUR = "session.xpPerHour";
    public static final String GP_PER_HOUR = "session.gpPerHour";
    public static final String MINUTES_UNTIL_BREAK = "session.minutesUntilBreak";
    public static final String RUNTIME_MINUTES = "session.runtimeMinutes";

    // categorical
    public static final String CURRENT_TASK = "task.current";
    public static final String ACCOUNT_MODE = "account.mode";
    public static final String TARGET_NAME = "combat.targetName";

    // flags
    public static final String FLAG_IN_COMBAT = "inCombat";
    public static final String FLAG_SKULLED_PLAYER_NEARBY = "skulledPlayerNearby";
    public static final String FLAG_BOSS_SPECIAL = "bossSpecialAttackIncoming";
    public static final String FLAG_STUCK = "stuck";
    public static final String FLAG_BANK_OPEN = "bankOpen";
    public static final String FLAG_HARDCORE = "hardcoreIronman";
}
