package com.aeglen.aio.ai;

/** Coarse risk buckets mapped from a continuous [0,1] score. */
public enum RiskLevel {
    SAFE(0.0), ELEVATED(0.35), HIGH(0.6), CRITICAL(0.85);

    private final double lowerBound;

    RiskLevel(double lowerBound) {
        this.lowerBound = lowerBound;
    }

    public double lowerBound() {
        return lowerBound;
    }

    public static RiskLevel fromScore(double score) {
        if (score < 0 || score > 1 || Double.isNaN(score)) {
            throw new IllegalArgumentException("score must be in [0,1]: " + score);
        }
        RiskLevel result = SAFE;
        for (RiskLevel level : values()) {
            if (score >= level.lowerBound) {
                result = level;
            }
        }
        return result;
    }
}
