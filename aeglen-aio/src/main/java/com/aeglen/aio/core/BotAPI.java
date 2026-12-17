package com.aeglen.aio.core;

import com.aeglen.aio.data.AccountMode;
import com.aeglen.aio.data.ChatMessage;
import com.aeglen.aio.data.EquipmentSlot;
import com.aeglen.aio.data.GameItem;
import com.aeglen.aio.data.GameObject;
import com.aeglen.aio.data.GroundItem;
import com.aeglen.aio.data.ItemDefinition;
import com.aeglen.aio.data.NpcTarget;
import com.aeglen.aio.data.PlayerState;
import com.aeglen.aio.data.Prayer;
import com.aeglen.aio.data.SkillType;
import com.aeglen.aio.data.TeleportSpec;
import com.aeglen.aio.data.WorldPoint;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;

/**
 * The single seam between the framework and any game client or server. Nothing outside an
 * adapter may touch client classes. Contract for every implementation:
 * <ul>
 *   <li>Queries return immutable snapshots, never live views, and never {@code null}.</li>
 *   <li>Actions return {@link ActionResult}; expected game conditions never throw.</li>
 *   <li>All methods are thread-safe (the overlay and async advisors read concurrently).</li>
 *   <li>{@link #stateVersion()} increases after every inventory, bank or equipment mutation
 *       so callers can detect that state changed underneath a decision.</li>
 * </ul>
 */
public interface BotAPI {

    // ---------------------------------------------------------------- session & ticks

    /** Monotonic game tick counter (600 ms per tick on a live server). */
    long currentTick();

    /** Increments on every login and logout. */
    long epoch();

    /** Increments on every inventory/bank/equipment change. */
    long stateVersion();

    /**
     * Blocks (live client) or advances (simulation) {@code ticks} game ticks.
     *
     * @return true if still logged in afterwards
     */
    boolean waitTicks(int ticks);

    boolean isLoggedIn();

    ActionResult login();

    /** Fails with {@link ActionFailure#IN_COMBAT} within the post-combat logout lockout. */
    ActionResult logout();

    AccountMode accountMode();

    // ---------------------------------------------------------------- player & skills

    PlayerState player();

    /** Real (unboosted) level 1..99. */
    int level(SkillType skill);

    long xp(SkillType skill);

    Map<SkillType, Long> allXp();

    /** Selects the melee style that receives combat XP (ATTACK, STRENGTH or DEFENCE). */
    ActionResult setAttackStyle(SkillType skill);

    ActionResult setRunning(boolean run);

    // ---------------------------------------------------------------- inventory

    int INVENTORY_SIZE = 28;

    /** Occupied slots in slot order. */
    List<GameItem> inventory();

    Optional<GameItem> inventorySlot(int slot);

    int freeInventorySlots();

    /** Total quantity of an item id, noted and unnoted combined. */
    long inventoryCount(int itemId);

    ActionResult dropSlot(int slot);

    /** Drops every unnoted and noted stack of the id. */
    ActionResult dropAll(int itemId);

    // ---------------------------------------------------------------- equipment

    Map<EquipmentSlot, GameItem> equipment();

    /** Equips an unnoted item from the inventory, swapping any worn item back into it. */
    ActionResult equip(int itemId);

    ActionResult unequip(EquipmentSlot slot);

    // ---------------------------------------------------------------- bank

    boolean isBankOpen();

    /** True when a bank booth/chest is close enough for {@link #openBank()}. */
    boolean isNearBank();

    ActionResult openBank();

    ActionResult closeBank();

    ActionResult deposit(int itemId, long quantity);

    ActionResult depositInventory();

    ActionResult depositEquipment();

    /** Withdraws as notes when {@code noted}; unnoted unstackables need one free slot each. */
    ActionResult withdraw(int itemId, long quantity, boolean noted);

    long bankCount(int itemId);

    List<GameItem> bankItems();

    // ---------------------------------------------------------------- world

    List<NpcTarget> npcs();

    Optional<NpcTarget> npc(int index);

    ActionResult attack(int npcIndex);

    List<GroundItem> groundItems();

    ActionResult pickUp(long groundItemUid);

    List<GameObject> objects();

    /** Starts an interaction such as "Chop down" or "Bank". Repeating actions continue until interrupted. */
    ActionResult interact(long objectUid, String action);

    // ---------------------------------------------------------------- movement

    ActionResult walkTo(WorldPoint destination);

    boolean isMoving();

    Optional<WorldPoint> destination();

    boolean isReachable(WorldPoint point);

    List<TeleportSpec> availableTeleports();

    ActionResult teleport(String teleportId);

    // ---------------------------------------------------------------- consumables & prayer

    ActionResult eat(int itemId);

    ActionResult drink(int itemId);

    ActionResult setPrayer(Prayer prayer, boolean active);

    Set<Prayer> activePrayers();

    // ---------------------------------------------------------------- grand exchange

    /** Buys into the bank. Fails with ACCOUNT_RESTRICTED for ironmen. */
    ActionResult geBuy(int itemId, long quantity, long maxUnitPrice);

    /** Sells from the inventory (noted or unnoted); coins go to the inventory. */
    ActionResult geSell(int itemId, long quantity, long minUnitPrice);

    OptionalLong gePrice(int itemId);

    /** Empty for free-to-play accounts. */
    OptionalInt membershipDaysRemaining();

    // ---------------------------------------------------------------- economy

    /** GE value of everything the account owns (inventory, bank, equipment, coins). */
    long netWorth();

    /** Net worth now minus net worth at session start. */
    long sessionProfit();

    Optional<ItemDefinition> itemDefinition(int itemId);

    // ---------------------------------------------------------------- humanization hooks

    ActionResult nudgeCamera(int yawDelta, int pitchDelta);

    ActionResult nudgeMouse(int dx, int dy);

    // ---------------------------------------------------------------- chat

    List<ChatMessage> recentChat(int max);

    ActionResult sendChat(String text);
}
