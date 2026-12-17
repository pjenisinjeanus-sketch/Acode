package com.aeglen.aio.ai;

import com.aeglen.aio.core.TickStamp;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Optional;
import java.util.Set;

/**
 * Structured, immutable, serialisable world summary handed to advisors. It is the
 * "JSON-like observation" of the tool-call contract: flat, typed and stamped, so the same
 * object feeds a utility scorer in-process or an out-of-band LLM via Jackson.
 */
public record Observation(TickStamp stamp, Map<String, Double> numeric, Map<String, String> categorical, Set<String> flags) {

    public Observation {
        if (stamp == null) {
            throw new IllegalArgumentException("stamp required");
        }
        numeric = Map.copyOf(numeric);
        categorical = Map.copyOf(categorical);
        flags = Set.copyOf(flags);
        for (Map.Entry<String, Double> e : numeric.entrySet()) {
            if (e.getValue().isNaN() || e.getValue().isInfinite()) {
                throw new IllegalArgumentException("non-finite feature " + e.getKey());
            }
        }
    }

    public OptionalDouble number(String key) {
        Double v = numeric.get(key);
        return v == null ? OptionalDouble.empty() : OptionalDouble.of(v);
    }

    /** Numeric feature or a caller-chosen default for absent features. */
    public double numberOr(String key, double fallback) {
        return numeric.getOrDefault(key, fallback);
    }

    public Optional<String> category(String key) {
        return Optional.ofNullable(categorical.get(key));
    }

    public boolean flag(String key) {
        return flags.contains(key);
    }

    public static Builder builder(TickStamp stamp) {
        return new Builder(stamp);
    }

    /** Mutable builder; not thread-safe, use per observation. */
    public static final class Builder {
        private final TickStamp stamp;
        private final Map<String, Double> numeric = new HashMap<>();
        private final Map<String, String> categorical = new HashMap<>();
        private final Set<String> flags = new HashSet<>();

        private Builder(TickStamp stamp) {
            this.stamp = stamp;
        }

        public Builder number(String key, double value) {
            numeric.put(key, value);
            return this;
        }

        public Builder category(String key, String value) {
            categorical.put(key, value);
            return this;
        }

        public Builder flag(String key, boolean set) {
            if (set) {
                flags.add(key);
            } else {
                flags.remove(key);
            }
            return this;
        }

        public Observation build() {
            return new Observation(stamp, numeric, categorical, flags);
        }
    }
}
