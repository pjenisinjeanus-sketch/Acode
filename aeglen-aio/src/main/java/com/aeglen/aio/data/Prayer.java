package com.aeglen.aio.data;

/**
 * Supported prayers. {@code drainEffect} follows the in-game drain-effect scale where
 * drain resistance is {@code 2 * prayerBonus + 60} and one point drains after
 * {@code resistance / drainEffect} ticks (summed across active prayers).
 */
public enum Prayer {
    THICK_SKIN(1, 1),
    BURST_OF_STRENGTH(4, 1),
    CLARITY_OF_THOUGHT(7, 1),
    ROCK_SKIN(10, 6),
    SUPERHUMAN_STRENGTH(13, 6),
    IMPROVED_REFLEXES(16, 6),
    RAPID_HEAL(22, 2),
    PROTECT_ITEM(25, 2),
    STEEL_SKIN(28, 12),
    ULTIMATE_STRENGTH(31, 12),
    INCREDIBLE_REFLEXES(34, 12),
    PROTECT_FROM_MAGIC(37, 12),
    PROTECT_FROM_MISSILES(40, 12),
    PROTECT_FROM_MELEE(43, 12),
    PIETY(70, 24);

    private final int levelRequired;
    private final int drainEffect;

    Prayer(int levelRequired, int drainEffect) {
        this.levelRequired = levelRequired;
        this.drainEffect = drainEffect;
    }

    public int levelRequired() {
        return levelRequired;
    }

    public int drainEffect() {
        return drainEffect;
    }

    public boolean protection() {
        return this == PROTECT_FROM_MAGIC || this == PROTECT_FROM_MISSILES || this == PROTECT_FROM_MELEE;
    }
}
