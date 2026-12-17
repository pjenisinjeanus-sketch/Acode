package com.aeglen.aio.data;

import java.util.List;

/**
 * Describes a teleport the adapter knows how to perform. {@code requiredItems} are
 * consumed on use when {@code consumesItems} is true (tablets, runes); otherwise they only
 * need to be present (jewellery charges are modelled as non-consumed for simplicity).
 * {@code viaPoh} marks teleports that route through the player-owned house.
 */
public record TeleportSpec(
        String id,
        String displayName,
        TeleportType type,
        WorldPoint destination,
        List<GameItem> requiredItems,
        boolean consumesItems,
        int castTicks,
        boolean viaPoh) {

    public enum TeleportType { SPELL, TABLET, JEWELLERY, POH_PORTAL_NEXUS, POH_JEWELLERY_BOX, HOUSE, OTHER }

    public TeleportSpec {
        if (id == null || id.isBlank() || displayName == null || type == null || destination == null) {
            throw new IllegalArgumentException("teleport id, name, type and destination required");
        }
        if (castTicks < 0) {
            throw new IllegalArgumentException("castTicks must be >= 0");
        }
        requiredItems = List.copyOf(requiredItems);
    }
}
