package com.aeglen.aio.data;

/**
 * The canonical XP-to-level curve. Pure and allocation-free after class init.
 */
public final class Experience {

    public static final int MAX_LEVEL = 99;
    /** Virtual cap used for overlevel display; XP itself caps at {@link #MAX_XP}. */
    public static final int MAX_VIRTUAL_LEVEL = 126;
    public static final long MAX_XP = 200_000_000L;

    private static final long[] XP_FOR_LEVEL = new long[MAX_VIRTUAL_LEVEL + 1];

    static {
        long points = 0;
        XP_FOR_LEVEL[1] = 0;
        for (int level = 1; level < MAX_VIRTUAL_LEVEL; level++) {
            points += (long) Math.floor(level + 300.0 * Math.pow(2.0, level / 7.0));
            XP_FOR_LEVEL[level + 1] = points / 4;
        }
    }

    private Experience() {
    }

    /** Minimum XP required to reach {@code level} (1..126). */
    public static long xpForLevel(int level) {
        if (level < 1 || level > MAX_VIRTUAL_LEVEL) {
            throw new IllegalArgumentException("level out of range 1.." + MAX_VIRTUAL_LEVEL + ": " + level);
        }
        return XP_FOR_LEVEL[level];
    }

    /** Real level (capped at 99) for an XP amount. */
    public static int levelForXp(long xp) {
        return Math.min(MAX_LEVEL, virtualLevelForXp(xp));
    }

    /** Virtual level (capped at 126) for an XP amount. */
    public static int virtualLevelForXp(long xp) {
        if (xp < 0) {
            throw new IllegalArgumentException("xp must be >= 0: " + xp);
        }
        int lo = 1;
        int hi = MAX_VIRTUAL_LEVEL;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (XP_FOR_LEVEL[mid] <= xp) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    /** XP remaining until {@code targetLevel}; zero if already reached. */
    public static long xpToLevel(long currentXp, int targetLevel) {
        return Math.max(0L, xpForLevel(targetLevel) - currentXp);
    }

    /** Adds XP without exceeding the hard cap. */
    public static long addCapped(long currentXp, long delta) {
        if (delta < 0) {
            throw new IllegalArgumentException("delta must be >= 0: " + delta);
        }
        return Math.min(MAX_XP, currentXp + delta);
    }
}
