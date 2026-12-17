package com.aeglen.aio.core;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Typed, thread-safe shared memory for tasks and advisors. Entries are scoped: EPOCH
 * entries (cached decisions, current targets, planned paths) are wiped whenever the decision
 * epoch changes so nothing computed before a logout or break is reused after it.
 */
public final class Blackboard {

    public enum Scope { SESSION, EPOCH }

    /** Typed key; equality is by name only, so names must be unique. */
    public record Key<T>(String name, Class<T> type, Scope scope) {
        public Key {
            if (name == null || name.isBlank() || type == null || scope == null) {
                throw new IllegalArgumentException("name, type and scope required");
            }
        }

        public static <T> Key<T> session(String name, Class<T> type) {
            return new Key<>(name, type, Scope.SESSION);
        }

        public static <T> Key<T> epoch(String name, Class<T> type) {
            return new Key<>(name, type, Scope.EPOCH);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key<?> k && k.name.equals(name);
        }

        @Override
        public int hashCode() {
            return name.hashCode();
        }
    }

    private record Slot(Key<?> key, Object value) {
    }

    private final Map<String, Slot> slots = new ConcurrentHashMap<>();

    public <T> void put(Key<T> key, T value) {
        Objects.requireNonNull(value, "blackboard values must be non-null; use remove()");
        if (!key.type().isInstance(value)) {
            throw new IllegalArgumentException("value type mismatch for " + key.name());
        }
        Slot existing = slots.putIfAbsent(key.name(), new Slot(key, value));
        if (existing != null) {
            if (!existing.key().type().equals(key.type()) || existing.key().scope() != key.scope()) {
                throw new IllegalArgumentException("key " + key.name() + " already registered with a different type/scope");
            }
            slots.put(key.name(), new Slot(key, value));
        }
    }

    public <T> Optional<T> get(Key<T> key) {
        Slot s = slots.get(key.name());
        if (s == null) {
            return Optional.empty();
        }
        if (!s.key().type().equals(key.type())) {
            throw new IllegalArgumentException("key " + key.name() + " holds " + s.key().type().getName());
        }
        return Optional.of(key.type().cast(s.value()));
    }

    public <T> Optional<T> remove(Key<T> key) {
        Optional<T> current = get(key);
        slots.remove(key.name());
        return current;
    }

    /** Removes every EPOCH-scoped entry; returns how many were removed. */
    public int clearEpochScoped() {
        int before = slots.size();
        slots.values().removeIf(s -> s.key().scope() == Scope.EPOCH);
        return before - slots.size();
    }

    public int size() {
        return slots.size();
    }
}
