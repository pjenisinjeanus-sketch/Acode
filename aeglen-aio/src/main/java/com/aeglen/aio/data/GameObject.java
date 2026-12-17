package com.aeglen.aio.data;

import java.util.List;

/**
 * Snapshot of an interactable scene object (tree, rock, bank booth, altar, portal...).
 */
public record GameObject(long uid, int objectId, String name, WorldPoint location, List<String> actions, boolean depleted) {

    public GameObject {
        if (name == null || name.isBlank() || location == null) {
            throw new IllegalArgumentException("name and location required");
        }
        actions = List.copyOf(actions);
    }

    public boolean hasAction(String action) {
        return actions.stream().anyMatch(a -> a.equalsIgnoreCase(action));
    }
}
