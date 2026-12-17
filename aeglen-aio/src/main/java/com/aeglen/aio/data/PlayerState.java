package com.aeglen.aio.data;

import java.util.OptionalInt;

/**
 * Immutable snapshot of the local player at one tick. {@code epoch} increments on every
 * login/logout so snapshots from before a break can never be mistaken for current state.
 */
public record PlayerState(
        boolean loggedIn,
        WorldPoint position,
        int currentHp,
        int maxHp,
        int prayerPoints,
        int maxPrayer,
        int runEnergy,
        boolean running,
        boolean moving,
        boolean animating,
        boolean inCombat,
        OptionalInt combatTargetIndex,
        SkillType attackStyleSkill,
        AccountMode accountMode,
        long tick,
        long epoch) {

    public PlayerState {
        if (position == null || combatTargetIndex == null || attackStyleSkill == null || accountMode == null) {
            throw new IllegalArgumentException("non-null fields required");
        }
        if (runEnergy < 0 || runEnergy > 100) {
            throw new IllegalArgumentException("runEnergy must be 0..100");
        }
    }

    public double hpRatio() {
        return maxHp == 0 ? 0.0 : (double) currentHp / maxHp;
    }

    public double prayerRatio() {
        return maxPrayer == 0 ? 0.0 : (double) prayerPoints / maxPrayer;
    }

    /** True when the player is doing nothing (not moving, animating or fighting). */
    public boolean idle() {
        return !moving && !animating && !inCombat;
    }
}
