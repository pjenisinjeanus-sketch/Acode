package com.aeglen.aio.config;

/** Inclusive integer range. */
public record IntRange(int min, int max) {

    public IntRange {
        Checks.require(min >= 0 && min <= max, "range must satisfy 0 <= min <= max: " + min + ".." + max);
    }

    public boolean contains(int value) {
        return value >= min && value <= max;
    }
}
