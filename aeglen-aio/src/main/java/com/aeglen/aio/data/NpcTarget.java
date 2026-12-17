package com.aeglen.aio.data;

/**
 * Immutable snapshot of one NPC instance at a specific game tick. {@code index} uniquely
 * identifies the spawned instance (two cows share an {@code npcId} but not an index).
 */
public record NpcTarget(
        int index,
        int npcId,
        String name,
        int combatLevel,
        int currentHp,
        int maxHp,
        WorldPoint location,
        boolean dead,
        boolean inCombat,
        boolean aggressive,
        long snapshotTick) {

    public NpcTarget {
        if (index < 0 || npcId < 0) {
            throw new IllegalArgumentException("index and npcId must be >= 0");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("npc name required");
        }
        if (maxHp <= 0 || currentHp < 0 || currentHp > maxHp) {
            throw new IllegalArgumentException("invalid hp " + currentHp + "/" + maxHp + " for " + name);
        }
        if (location == null) {
            throw new IllegalArgumentException("location required");
        }
        if (dead && currentHp != 0) {
            throw new IllegalArgumentException("dead npc must have 0 hp");
        }
    }

    /** True if the NPC can be attacked right now (alive and not fighting someone else). */
    public boolean attackable() {
        return !dead && !inCombat;
    }

    public double hpRatio() {
        return (double) currentHp / maxHp;
    }

    /** Convenience for lookups by id lists. */
    public boolean matchesAny(int[] ids) {
        for (int id : ids) {
            if (id == npcId) {
                return true;
            }
        }
        return false;
    }
}
