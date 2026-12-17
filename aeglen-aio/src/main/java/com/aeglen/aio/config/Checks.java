package com.aeglen.aio.config;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Validation helpers shared by the config records' compact constructors. */
final class Checks {

    private Checks() {
    }

    static void require(boolean condition, String message) {
        if (!condition) {
            throw new ConfigValidationException(message);
        }
    }

    static String nonBlank(String value, String field) {
        require(value != null && !value.isBlank(), field + " must be a non-blank string");
        return value;
    }

    static <T> T nonNull(T value, String field) {
        require(value != null, field + " is required");
        return value;
    }

    static <T> List<T> list(List<T> value, String field) {
        require(value != null, field + " is required (use [] for none)");
        for (T t : value) {
            require(t != null, field + " must not contain null");
        }
        return List.copyOf(value);
    }

    static <V> Map<String, V> map(Map<String, V> value, String field) {
        require(value != null, field + " is required (use {} for none)");
        return Map.copyOf(value);
    }

    static int range(int value, int min, int max, String field) {
        require(value >= min && value <= max, field + " must be in [" + min + "," + max + "]: " + value);
        return value;
    }

    static long range(long value, long min, long max, String field) {
        require(value >= min && value <= max, field + " must be in [" + min + "," + max + "]: " + value);
        return value;
    }

    static double range(double value, double min, double max, String field) {
        require(!Double.isNaN(value) && value >= min && value <= max, field + " must be in [" + min + "," + max + "]: " + value);
        return value;
    }

    static <T, K> void unique(Collection<T> items, Function<T, K> key, String field) {
        Set<K> seen = new HashSet<>();
        for (T item : items) {
            require(seen.add(key.apply(item)), field + " contains duplicate " + key.apply(item));
        }
    }
}
