package com.aeglen.aio.adapter;

import com.aeglen.aio.core.ActionFailure;
import com.aeglen.aio.core.ActionResult;
import com.aeglen.aio.core.BotAPI;
import com.aeglen.aio.data.AccountMode;
import com.aeglen.aio.data.Area;
import com.aeglen.aio.data.ChatMessage;
import com.aeglen.aio.data.EquipmentSlot;
import com.aeglen.aio.data.Experience;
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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;

/**
 * Deterministic, thread-safe, in-memory game server implementing {@link BotAPI}.
 *
 * <p><b>Determinism:</b> all randomness comes from one seeded {@link Random} used only while
 * holding this object's monitor, and time only advances through {@link #tick()} /
 * {@link #waitTicks(int)}. Same seed + same world + same call sequence ⇒ identical state.
 *
 * <p><b>Thread safety:</b> every public method is {@code synchronized}; queries return
 * immutable snapshots.
 *
 * <p><b>Modelled mechanics:</b> 28-slot inventory with stack rules (stackables and notes take
 * one slot), bank with noted withdrawals, equipment swaps, the real XP curve (stored in tenths
 * of XP like the game), 1/2-tile-per-tick walking/running with run energy, blocked tiles with
 * axis-fallback stepping (enough for safespots), gathering with level-scaled success and
 * depletion/respawn, melee combat with accuracy/max-hit rolls, NPC retaliation, aggression,
 * death drops and respawn, ground-item despawn, prayer drain, food/potion consumption,
 * teleports with item costs and cast time, an instant-fill Grand Exchange, logout combat
 * lockout and session net-worth profit.
 *
 * <p><b>Simplifications (documented, deliberate):</b> bank withdrawals are all-or-nothing
 * rather than partial; GE offers fill instantly at the catalogue price and bought items go to
 * the bank; there is a single local player; pathing is greedy (no A*), so tasks see
 * {@link ActionFailure#UNREACHABLE} or a stalled walk where a real path would detour.
 */
public final class SimulatedServerBotAPI implements BotAPI {

    public static final int LOGOUT_COMBAT_LOCK_TICKS = 16;
    public static final int GATHER_INTERVAL_TICKS = 4;
    public static final int PLAYER_ATTACK_SPEED_TICKS = 4;
    public static final int GROUND_ITEM_DESPAWN_TICKS = 200;
    public static final int HP_REGEN_INTERVAL_TICKS = 100;
    public static final int EAT_DELAY_TICKS = 3;
    public static final int DRINK_DELAY_TICKS = 2;
    public static final int MAX_CHAT_HISTORY = 100;
    public static final int MAX_ATTACK_DISTANCE = 15;
    public static final int AGGRESSION_RADIUS = 3;
    public static final int NPC_DISENGAGE_TICKS = 16;
    public static final int BANK_REACH = 2;
    public static final long MAX_STACK = Integer.MAX_VALUE;
    public static final int COINS_ID = 995;
    private static final int PRAYER_DRAIN_RESISTANCE = 60;
    private static final int RUN_DRAIN_PER_TICK = 67;   // hundredths of energy
    private static final int RUN_REGEN_PER_TICK = 30;   // hundredths of energy
    private static final long BANK_BOOTH_UID_BASE = 9_000_000L;

    // ----------------------------------------------------------------- world definitions

    /** A gatherable scene object (tree, rock, fishing spot). */
    public record ResourceSpawn(
            long uid,
            int objectId,
            String name,
            WorldPoint location,
            String action,
            SkillType skill,
            int levelRequired,
            double xpPerItem,
            int productItemId,
            double baseSuccess,
            double depleteChance,
            int respawnTicks,
            List<Integer> toolItemIds) {

        public ResourceSpawn {
            if (name == null || location == null || action == null || skill == null) {
                throw new IllegalArgumentException("resource fields required");
            }
            if (levelRequired < 1 || levelRequired > Experience.MAX_LEVEL || xpPerItem < 0) {
                throw new IllegalArgumentException("invalid level/xp for " + name);
            }
            if (baseSuccess <= 0 || baseSuccess > 1 || depleteChance < 0 || depleteChance > 1 || respawnTicks < 0) {
                throw new IllegalArgumentException("invalid probabilities/respawn for " + name);
            }
            toolItemIds = List.copyOf(toolItemIds);
        }
    }

    /** One roll on an NPC's drop table. */
    public record DropEntry(int itemId, int minQuantity, int maxQuantity, double chance, boolean noted) {
        public DropEntry {
            if (minQuantity <= 0 || maxQuantity < minQuantity || chance <= 0 || chance > 1) {
                throw new IllegalArgumentException("invalid drop entry for item " + itemId);
            }
        }
    }

    /** An NPC spawn point and its combat stats. */
    public record NpcSpawn(
            int npcId,
            String name,
            int combatLevel,
            int maxHp,
            WorldPoint spawn,
            int attackLevel,
            int defenceLevel,
            int maxHit,
            int attackSpeedTicks,
            boolean aggressive,
            int respawnTicks,
            List<DropEntry> drops) {

        public NpcSpawn {
            if (name == null || spawn == null) {
                throw new IllegalArgumentException("npc name and spawn required");
            }
            if (maxHp <= 0 || attackSpeedTicks <= 0 || maxHit < 0 || respawnTicks < 1 || attackLevel < 1 || defenceLevel < 1) {
                throw new IllegalArgumentException("invalid stats for " + name);
            }
            drops = List.copyOf(drops);
        }
    }

    // ----------------------------------------------------------------- mutable internals

    private static final class SimNpc {
        final int index;
        final NpcSpawn spawn;
        WorldPoint location;
        int hp;
        long respawnAtTick = -1;
        boolean targetingPlayer;
        long lastEngagedTick = Long.MIN_VALUE / 2;
        long nextAttackTick;

        SimNpc(int index, NpcSpawn spawn) {
            this.index = index;
            this.spawn = spawn;
            this.location = spawn.spawn();
            this.hp = spawn.maxHp();
        }

        boolean dead() {
            return respawnAtTick >= 0;
        }
    }

    private static final class SimResource {
        final ResourceSpawn spec;
        long depletedUntilTick = -1;

        SimResource(ResourceSpawn spec) {
            this.spec = spec;
        }

        boolean depleted(long tick) {
            return depletedUntilTick > tick;
        }
    }

    private record SimGround(long uid, GameItem item, WorldPoint location, long despawnTick) {
    }

    // ----------------------------------------------------------------- state

    private final Random rng;
    private final String playerName;
    private final Map<Integer, ItemDefinition> items;
    private final GameItem[] inventory = new GameItem[INVENTORY_SIZE];
    private final LinkedHashMap<Integer, Long> bank = new LinkedHashMap<>();
    private final EnumMap<EquipmentSlot, GameItem> equipment = new EnumMap<>(EquipmentSlot.class);
    private final EnumMap<SkillType, Long> xpTenths = new EnumMap<>(SkillType.class);
    private final List<SimNpc> npcs = new ArrayList<>();
    private final LinkedHashMap<Long, SimResource> resources = new LinkedHashMap<>();
    private final LinkedHashMap<Long, SimGround> ground = new LinkedHashMap<>();
    private final List<Area> bankAreas;
    private final Area geArea;
    private final LinkedHashMap<String, TeleportSpec> teleports = new LinkedHashMap<>();
    private final Set<WorldPoint> blocked;
    private final int maxX;
    private final int maxY;
    private final WorldPoint respawnPoint;
    private final boolean members;
    private final OptionalInt membershipDays;
    private final Deque<ChatMessage> chat = new ArrayDeque<>();
    private final EnumSet<Prayer> activePrayers = EnumSet.noneOf(Prayer.class);
    private final long startNetWorth;

    private AccountMode accountMode;
    private long tick;
    private long epoch;
    private long stateVersion;
    private boolean loggedIn = true;
    private WorldPoint position;
    private WorldPoint destination;
    private boolean running;
    private int runEnergy100 = 10_000;
    private int currentHp;
    private int prayerPoints;
    private int prayerDrainAccumulator;
    private SkillType attackStyle = SkillType.ATTACK;
    private boolean bankOpen;
    private long gatherTargetUid = -1;
    private long nextGatherTick;
    private int combatTargetIndex = -1;
    private long nextPlayerAttackTick;
    private long lastCombatTick = Long.MIN_VALUE / 2;
    private long consumeLockUntilTick;
    private long teleportArrivalTick = -1;
    private WorldPoint teleportDestination;
    private long nextGroundUid = 1;
    private int cameraYaw;
    private int cameraPitch = 256;
    private int mouseX = 380;
    private int mouseY = 250;
    private int deaths;
    private int kills;

    private SimulatedServerBotAPI(Builder b) {
        this.rng = new Random(b.seed);
        this.playerName = b.playerName;
        this.items = Map.copyOf(b.items);
        this.accountMode = b.accountMode;
        this.members = b.members;
        this.membershipDays = b.membershipDays;
        this.bankAreas = List.copyOf(b.bankAreas);
        this.geArea = b.geArea;
        this.blocked = Set.copyOf(b.blocked);
        this.maxX = b.maxX;
        this.maxY = b.maxY;
        this.respawnPoint = b.respawnPoint;
        this.position = b.start;
        for (SkillType s : SkillType.values()) {
            int level = b.levels.getOrDefault(s, s.startingLevel());
            xpTenths.put(s, Experience.xpForLevel(level) * 10);
        }
        this.currentHp = level(SkillType.HITPOINTS);
        this.prayerPoints = level(SkillType.PRAYER);
        for (GameItem g : b.inventory) {
            ItemDefinition def = definitionOrThrow(g.id());
            if (!canAdd(def, g.quantity(), g.noted())) {
                throw new IllegalArgumentException("starter inventory does not fit: " + g.name());
            }
            addInventory(def, g.quantity(), g.noted());
        }
        b.bank.forEach((id, qty) -> {
            definitionOrThrow(id);
            if (qty <= 0) {
                throw new IllegalArgumentException("bank quantity must be > 0 for " + id);
            }
            bank.put(id, qty);
        });
        b.equipment.forEach((slot, id) -> {
            ItemDefinition def = definitionOrThrow(id);
            if (def.equipSlot() != slot) {
                throw new IllegalArgumentException(def.name() + " does not go in " + slot);
            }
            equipment.put(slot, def.stack(1, false));
        });
        for (ResourceSpawn r : b.resources) {
            definitionOrThrow(r.productItemId());
            if (resources.put(r.uid(), new SimResource(r)) != null) {
                throw new IllegalArgumentException("duplicate resource uid " + r.uid());
            }
        }
        for (NpcSpawn n : b.npcs) {
            n.drops().forEach(d -> definitionOrThrow(d.itemId()));
            npcs.add(new SimNpc(npcs.size(), n));
        }
        for (TeleportSpec t : b.teleports) {
            t.requiredItems().forEach(i -> definitionOrThrow(i.id()));
            if (teleports.put(t.id(), t) != null) {
                throw new IllegalArgumentException("duplicate teleport id " + t.id());
            }
        }
        if (!inBounds(position) || blocked.contains(position)) {
            throw new IllegalArgumentException("start position is out of bounds or blocked: " + position);
        }
        this.startNetWorth = computeNetWorth();
    }

    public static Builder builder() {
        return new Builder();
    }

    // ----------------------------------------------------------------- simulation control

    /** Advances the world by exactly one game tick. */
    public synchronized void tick() {
        tick++;
        processRespawnsAndDespawns();
        if (loggedIn) {
            processTeleport();
            processMovement();
            processGathering();
            processCombat();
            processPrayerDrain();
            processRegeneration();
        }
    }

    public synchronized int deathCount() {
        return deaths;
    }

    public synchronized int killCount() {
        return kills;
    }

    public synchronized int cameraYaw() {
        return cameraYaw;
    }

    public synchronized int cameraPitch() {
        return cameraPitch;
    }

    /** Simulates another player or the server speaking. */
    public synchronized void injectChat(ChatMessage.ChatType type, String sender, String text) {
        appendChat(new ChatMessage(type, sender, text, tick));
    }

    // ----------------------------------------------------------------- session & ticks

    @Override
    public synchronized long currentTick() {
        return tick;
    }

    @Override
    public synchronized long epoch() {
        return epoch;
    }

    @Override
    public synchronized long stateVersion() {
        return stateVersion;
    }

    @Override
    public synchronized boolean waitTicks(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks must be >= 0");
        }
        for (int i = 0; i < ticks; i++) {
            tick();
        }
        return loggedIn;
    }

    @Override
    public synchronized boolean isLoggedIn() {
        return loggedIn;
    }

    @Override
    public synchronized ActionResult login() {
        if (loggedIn) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "already logged in");
        }
        loggedIn = true;
        epoch++;
        return ActionResult.ok("logged in");
    }

    @Override
    public synchronized ActionResult logout() {
        if (!loggedIn) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "already logged out");
        }
        if (tick - lastCombatTick < LOGOUT_COMBAT_LOCK_TICKS) {
            return ActionResult.fail(ActionFailure.IN_COMBAT, "cannot log out within " + LOGOUT_COMBAT_LOCK_TICKS + " ticks of combat");
        }
        loggedIn = false;
        epoch++;
        destination = null;
        bankOpen = false;
        gatherTargetUid = -1;
        combatTargetIndex = -1;
        activePrayers.clear();
        teleportArrivalTick = -1;
        teleportDestination = null;
        for (SimNpc n : npcs) {
            n.targetingPlayer = false;
        }
        return ActionResult.ok("logged out");
    }

    @Override
    public synchronized AccountMode accountMode() {
        return accountMode;
    }

    // ----------------------------------------------------------------- player & skills

    @Override
    public synchronized PlayerState player() {
        boolean moving = destination != null;
        boolean inCombat = combatTargetIndex >= 0 || tick - lastCombatTick < 8;
        boolean gathering = gatherTargetUid >= 0 && !moving;
        boolean animating = gathering || teleportArrivalTick >= 0 || (combatTargetIndex >= 0 && !moving);
        return new PlayerState(loggedIn, position, currentHp, level(SkillType.HITPOINTS), prayerPoints, level(SkillType.PRAYER),
                runEnergy100 / 100, running, moving, animating, inCombat,
                combatTargetIndex >= 0 ? OptionalInt.of(combatTargetIndex) : OptionalInt.empty(),
                attackStyle, accountMode, tick, epoch);
    }

    @Override
    public synchronized int level(SkillType skill) {
        return Experience.levelForXp(xp(skill));
    }

    @Override
    public synchronized long xp(SkillType skill) {
        return xpTenths.get(skill) / 10;
    }

    @Override
    public synchronized Map<SkillType, Long> allXp() {
        EnumMap<SkillType, Long> out = new EnumMap<>(SkillType.class);
        xpTenths.forEach((k, v) -> out.put(k, v / 10));
        return Collections.unmodifiableMap(out);
    }

    @Override
    public synchronized ActionResult setAttackStyle(SkillType skill) {
        if (!skill.meleeStyle()) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, skill + " is not a melee style");
        }
        if (attackStyle == skill) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "style already " + skill);
        }
        attackStyle = skill;
        return ActionResult.ok();
    }

    @Override
    public synchronized ActionResult setRunning(boolean run) {
        Optional<ActionResult> gate = requireLoggedIn();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (running == run) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "run already " + run);
        }
        if (run && runEnergy100 < 100) {
            return ActionResult.fail(ActionFailure.MISSING_REQUIREMENT, "no run energy");
        }
        running = run;
        return ActionResult.ok();
    }

    // ----------------------------------------------------------------- inventory

    @Override
    public synchronized List<GameItem> inventory() {
        List<GameItem> out = new ArrayList<>();
        for (GameItem g : inventory) {
            if (g != null) {
                out.add(g);
            }
        }
        return List.copyOf(out);
    }

    @Override
    public synchronized Optional<GameItem> inventorySlot(int slot) {
        if (slot < 0 || slot >= INVENTORY_SIZE) {
            return Optional.empty();
        }
        return Optional.ofNullable(inventory[slot]);
    }

    @Override
    public synchronized int freeInventorySlots() {
        int free = 0;
        for (GameItem g : inventory) {
            if (g == null) {
                free++;
            }
        }
        return free;
    }

    @Override
    public synchronized long inventoryCount(int itemId) {
        long total = 0;
        for (GameItem g : inventory) {
            if (g != null && g.id() == itemId) {
                total += g.quantity();
            }
        }
        return total;
    }

    @Override
    public synchronized ActionResult dropSlot(int slot) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (slot < 0 || slot >= INVENTORY_SIZE) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "slot out of range: " + slot);
        }
        GameItem g = inventory[slot];
        if (g == null) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "slot " + slot + " is empty");
        }
        inventory[slot] = null;
        spawnGround(g, position);
        mutated();
        return ActionResult.ok("dropped " + g.name());
    }

    @Override
    public synchronized ActionResult dropAll(int itemId) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        int dropped = 0;
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            GameItem g = inventory[i];
            if (g != null && g.id() == itemId) {
                inventory[i] = null;
                spawnGround(g, position);
                dropped++;
            }
        }
        if (dropped == 0) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "no item " + itemId + " in inventory");
        }
        mutated();
        return ActionResult.ok("dropped " + dropped + " stacks");
    }

    // ----------------------------------------------------------------- equipment

    @Override
    public synchronized Map<EquipmentSlot, GameItem> equipment() {
        return Collections.unmodifiableMap(new EnumMap<>(equipment));
    }

    @Override
    public synchronized ActionResult equip(int itemId) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        Optional<ItemDefinition> def = itemDefinitionInternal(itemId);
        if (def.isEmpty()) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "unknown item " + itemId);
        }
        if (!def.get().equipable()) {
            return ActionResult.fail(ActionFailure.NOT_EQUIPABLE, def.get().name() + " cannot be worn");
        }
        int slot = findSlot(itemId, false);
        if (slot < 0) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "no unnoted " + def.get().name() + " in inventory");
        }
        GameItem worn = equipment.get(def.get().equipSlot());
        inventory[slot] = null;
        equipment.put(def.get().equipSlot(), def.get().stack(1, false));
        if (worn != null) {
            inventory[slot] = worn;
        }
        mutated();
        return ActionResult.ok("equipped " + def.get().name());
    }

    @Override
    public synchronized ActionResult unequip(EquipmentSlot slot) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        GameItem worn = equipment.get(slot);
        if (worn == null) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "nothing worn in " + slot);
        }
        ItemDefinition def = definitionOrThrow(worn.id());
        if (!canAdd(def, 1, false)) {
            return ActionResult.fail(ActionFailure.INVENTORY_FULL, "no space to unequip " + worn.name());
        }
        equipment.remove(slot);
        addInventory(def, 1, false);
        mutated();
        return ActionResult.ok("unequipped " + worn.name());
    }

    // ----------------------------------------------------------------- bank

    @Override
    public synchronized boolean isBankOpen() {
        return bankOpen;
    }

    @Override
    public synchronized boolean isNearBank() {
        return nearBankInternal();
    }

    @Override
    public synchronized ActionResult openBank() {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (!accountMode.bankAllowed()) {
            return ActionResult.fail(ActionFailure.BANK_RESTRICTED, accountMode + " cannot use the bank");
        }
        if (bankOpen) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "bank already open");
        }
        if (!nearBankInternal()) {
            return ActionResult.fail(ActionFailure.BANK_NOT_NEARBY, "no bank within " + BANK_REACH + " tiles of " + position);
        }
        destination = null;
        gatherTargetUid = -1;
        bankOpen = true;
        return ActionResult.ok("bank opened");
    }

    @Override
    public synchronized ActionResult closeBank() {
        if (!bankOpen) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "bank already closed");
        }
        bankOpen = false;
        return ActionResult.ok("bank closed");
    }

    @Override
    public synchronized ActionResult deposit(int itemId, long quantity) {
        Optional<ActionResult> gate = requireBankOpen();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (quantity <= 0) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "quantity must be > 0");
        }
        long have = inventoryCount(itemId);
        if (have == 0) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "no item " + itemId + " in inventory");
        }
        if (have < quantity) {
            return ActionResult.fail(ActionFailure.INSUFFICIENT_QUANTITY, "have " + have + ", asked " + quantity);
        }
        if (bank.getOrDefault(itemId, 0L) + quantity > MAX_STACK) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "bank stack limit exceeded");
        }
        removeInventory(itemId, quantity, true);
        bank.merge(itemId, quantity, Long::sum);
        mutated();
        return ActionResult.ok("deposited " + quantity + " x " + itemId);
    }

    @Override
    public synchronized ActionResult depositInventory() {
        Optional<ActionResult> gate = requireBankOpen();
        if (gate.isPresent()) {
            return gate.get();
        }
        int moved = 0;
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            GameItem g = inventory[i];
            if (g != null) {
                if (bank.getOrDefault(g.id(), 0L) + g.quantity() > MAX_STACK) {
                    return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "bank stack limit exceeded for " + g.name()
                            + " after depositing " + moved + " stacks");
                }
                bank.merge(g.id(), g.quantity(), Long::sum);
                inventory[i] = null;
                moved++;
            }
        }
        if (moved == 0) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "inventory already empty");
        }
        mutated();
        return ActionResult.ok("deposited " + moved + " stacks");
    }

    @Override
    public synchronized ActionResult depositEquipment() {
        Optional<ActionResult> gate = requireBankOpen();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (equipment.isEmpty()) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "nothing worn");
        }
        equipment.values().forEach(g -> bank.merge(g.id(), g.quantity(), Long::sum));
        int count = equipment.size();
        equipment.clear();
        mutated();
        return ActionResult.ok("deposited " + count + " worn items");
    }

    @Override
    public synchronized ActionResult withdraw(int itemId, long quantity, boolean noted) {
        Optional<ActionResult> gate = requireBankOpen();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (quantity <= 0) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "quantity must be > 0");
        }
        Optional<ItemDefinition> def = itemDefinitionInternal(itemId);
        if (def.isEmpty()) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "unknown item " + itemId);
        }
        long banked = bank.getOrDefault(itemId, 0L);
        if (banked == 0) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, def.get().name() + " not in bank");
        }
        if (banked < quantity) {
            return ActionResult.fail(ActionFailure.INSUFFICIENT_QUANTITY, "bank has " + banked + " " + def.get().name() + ", asked " + quantity);
        }
        if (noted && !def.get().noteable()) {
            return ActionResult.fail(ActionFailure.NOT_NOTEABLE, def.get().name() + " cannot be noted");
        }
        boolean asNotes = noted && !def.get().stackable();
        if (!canAdd(def.get(), quantity, asNotes)) {
            return ActionResult.fail(ActionFailure.INVENTORY_FULL, "not enough space for " + quantity + " " + def.get().name());
        }
        addInventory(def.get(), quantity, asNotes);
        if (banked == quantity) {
            bank.remove(itemId);
        } else {
            bank.put(itemId, banked - quantity);
        }
        mutated();
        return ActionResult.ok("withdrew " + quantity + " " + def.get().name() + (asNotes ? " (noted)" : ""));
    }

    @Override
    public synchronized long bankCount(int itemId) {
        return bank.getOrDefault(itemId, 0L);
    }

    @Override
    public synchronized List<GameItem> bankItems() {
        List<GameItem> out = new ArrayList<>(bank.size());
        bank.forEach((id, qty) -> out.add(definitionOrThrow(id).stack(qty, false)));
        return List.copyOf(out);
    }

    // ----------------------------------------------------------------- world

    @Override
    public synchronized List<NpcTarget> npcs() {
        List<NpcTarget> out = new ArrayList<>(npcs.size());
        for (SimNpc n : npcs) {
            out.add(snapshot(n));
        }
        return List.copyOf(out);
    }

    @Override
    public synchronized Optional<NpcTarget> npc(int index) {
        if (index < 0 || index >= npcs.size()) {
            return Optional.empty();
        }
        return Optional.of(snapshot(npcs.get(index)));
    }

    @Override
    public synchronized ActionResult attack(int npcIndex) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (npcIndex < 0 || npcIndex >= npcs.size()) {
            return ActionResult.fail(ActionFailure.TARGET_NOT_FOUND, "no npc with index " + npcIndex);
        }
        SimNpc n = npcs.get(npcIndex);
        if (n.dead()) {
            return ActionResult.fail(ActionFailure.TARGET_DEAD, n.spawn.name() + " is dead");
        }
        int distance = position.distanceTo(n.location);
        if (distance == Integer.MAX_VALUE) {
            return ActionResult.fail(ActionFailure.UNREACHABLE, n.spawn.name() + " is on another plane");
        }
        if (distance > MAX_ATTACK_DISTANCE) {
            return ActionResult.fail(ActionFailure.OUT_OF_RANGE, n.spawn.name() + " is " + distance + " tiles away");
        }
        if (combatTargetIndex == npcIndex) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "already attacking " + n.spawn.name());
        }
        gatherTargetUid = -1;
        bankOpen = false;
        combatTargetIndex = npcIndex;
        if (!position.adjacentTo(n.location)) {
            Optional<WorldPoint> approach = adjacentApproachTile(n.location);
            if (approach.isEmpty()) {
                combatTargetIndex = -1;
                return ActionResult.fail(ActionFailure.UNREACHABLE, "no free tile next to " + n.spawn.name());
            }
            destination = approach.get();
        }
        return ActionResult.ok("attacking " + n.spawn.name());
    }

    @Override
    public synchronized List<GroundItem> groundItems() {
        List<GroundItem> out = new ArrayList<>(ground.size());
        for (SimGround g : ground.values()) {
            ItemDefinition def = definitionOrThrow(g.item().id());
            out.add(new GroundItem(g.uid(), g.item(), g.location(), def.gePrice(), def.tradeable(), g.despawnTick()));
        }
        return List.copyOf(out);
    }

    @Override
    public synchronized ActionResult pickUp(long groundItemUid) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        SimGround g = ground.get(groundItemUid);
        if (g == null) {
            return ActionResult.fail(ActionFailure.TARGET_NOT_FOUND, "ground item " + groundItemUid + " is gone");
        }
        int distance = position.distanceTo(g.location());
        if (distance > 1) {
            return ActionResult.fail(ActionFailure.OUT_OF_RANGE, g.item().name() + " is " + (distance == Integer.MAX_VALUE ? "on another plane" : distance + " tiles away"));
        }
        ItemDefinition def = definitionOrThrow(g.item().id());
        if (!canAdd(def, g.item().quantity(), g.item().noted())) {
            return ActionResult.fail(ActionFailure.INVENTORY_FULL, "no space for " + g.item().name());
        }
        ground.remove(groundItemUid);
        addInventory(def, g.item().quantity(), g.item().noted());
        mutated();
        return ActionResult.ok("picked up " + g.item().quantity() + " " + g.item().name());
    }

    @Override
    public synchronized List<GameObject> objects() {
        List<GameObject> out = new ArrayList<>();
        for (SimResource r : resources.values()) {
            ResourceSpawn s = r.spec;
            out.add(new GameObject(s.uid(), s.objectId(), s.name(), s.location(), List.of(s.action()), r.depleted(tick)));
        }
        for (int i = 0; i < bankAreas.size(); i++) {
            out.add(new GameObject(BANK_BOOTH_UID_BASE + i, 10355, "Bank booth", bankAreas.get(i).centre(), List.of("Bank"), false));
        }
        return List.copyOf(out);
    }

    @Override
    public synchronized ActionResult interact(long objectUid, String action) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (action == null || action.isBlank()) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "action required");
        }
        long boothIndex = objectUid - BANK_BOOTH_UID_BASE;
        if (boothIndex >= 0 && boothIndex < bankAreas.size()) {
            if (!action.equalsIgnoreCase("Bank")) {
                return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "bank booth has no action " + action);
            }
            return openBank();
        }
        SimResource r = resources.get(objectUid);
        if (r == null) {
            return ActionResult.fail(ActionFailure.TARGET_NOT_FOUND, "no object " + objectUid);
        }
        ResourceSpawn s = r.spec;
        if (!s.action().equalsIgnoreCase(action)) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, s.name() + " has no action " + action);
        }
        if (r.depleted(tick)) {
            return ActionResult.fail(ActionFailure.TARGET_DEAD, s.name() + " is depleted");
        }
        if (level(s.skill()) < s.levelRequired()) {
            return ActionResult.fail(ActionFailure.LEVEL_TOO_LOW, s.name() + " needs " + s.skill() + " " + s.levelRequired());
        }
        if (!hasTool(s)) {
            return ActionResult.fail(ActionFailure.MISSING_REQUIREMENT, "no tool for " + s.name());
        }
        if (!canAdd(definitionOrThrow(s.productItemId()), 1, false)) {
            return ActionResult.fail(ActionFailure.INVENTORY_FULL, "inventory full");
        }
        if (position.distanceTo(s.location()) == Integer.MAX_VALUE) {
            return ActionResult.fail(ActionFailure.UNREACHABLE, s.name() + " is on another plane");
        }
        if (!position.adjacentTo(s.location())) {
            Optional<WorldPoint> approach = adjacentApproachTile(s.location());
            if (approach.isEmpty()) {
                return ActionResult.fail(ActionFailure.UNREACHABLE, "no free tile next to " + s.name());
            }
            destination = approach.get();
        }
        combatTargetIndex = -1;
        bankOpen = false;
        gatherTargetUid = objectUid;
        nextGatherTick = tick + 1;
        return ActionResult.ok(s.action() + " " + s.name());
    }

    // ----------------------------------------------------------------- movement

    @Override
    public synchronized ActionResult walkTo(WorldPoint target) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (!isReachableInternal(target)) {
            return ActionResult.fail(ActionFailure.UNREACHABLE, target + " is blocked, out of bounds or on another plane");
        }
        if (target.equals(position)) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, "already at " + target);
        }
        bankOpen = false;
        gatherTargetUid = -1;
        combatTargetIndex = -1;
        destination = target;
        return ActionResult.ok("walking to " + target);
    }

    @Override
    public synchronized boolean isMoving() {
        return destination != null;
    }

    @Override
    public synchronized Optional<WorldPoint> destination() {
        return Optional.ofNullable(destination);
    }

    @Override
    public synchronized boolean isReachable(WorldPoint point) {
        return isReachableInternal(point);
    }

    @Override
    public synchronized List<TeleportSpec> availableTeleports() {
        return List.copyOf(teleports.values());
    }

    @Override
    public synchronized ActionResult teleport(String teleportId) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        TeleportSpec spec = teleports.get(teleportId);
        if (spec == null) {
            return ActionResult.fail(ActionFailure.UNKNOWN_TELEPORT, "unknown teleport " + teleportId);
        }
        for (GameItem req : spec.requiredItems()) {
            if (inventoryCount(req.id()) < req.quantity()) {
                return ActionResult.fail(ActionFailure.MISSING_REQUIREMENT, spec.displayName() + " needs " + req.quantity() + " x " + req.name());
            }
        }
        if (spec.consumesItems()) {
            for (GameItem req : spec.requiredItems()) {
                removeInventory(req.id(), req.quantity(), false);
            }
            mutated();
        }
        destination = null;
        gatherTargetUid = -1;
        combatTargetIndex = -1;
        bankOpen = false;
        if (spec.castTicks() == 0) {
            position = spec.destination();
        } else {
            teleportArrivalTick = tick + spec.castTicks();
            teleportDestination = spec.destination();
        }
        return ActionResult.ok("teleporting via " + spec.displayName());
    }

    // ----------------------------------------------------------------- consumables & prayer

    @Override
    public synchronized ActionResult eat(int itemId) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        Optional<ItemDefinition> def = itemDefinitionInternal(itemId);
        if (def.isEmpty() || def.get().healAmount() == 0) {
            return ActionResult.fail(ActionFailure.NOT_CONSUMABLE, "item " + itemId + " is not food");
        }
        if (tick < consumeLockUntilTick) {
            return ActionResult.fail(ActionFailure.BUSY, "still eating/drinking");
        }
        int slot = findSlot(itemId, false);
        if (slot < 0) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "no unnoted " + def.get().name());
        }
        consumeFromSlot(slot);
        int maxHp = level(SkillType.HITPOINTS);
        int healed = Math.min(def.get().healAmount(), Math.max(0, maxHp - currentHp));
        currentHp += healed;
        consumeLockUntilTick = tick + EAT_DELAY_TICKS;
        if (combatTargetIndex >= 0) {
            nextPlayerAttackTick = Math.max(nextPlayerAttackTick, tick) + EAT_DELAY_TICKS;
        }
        mutated();
        return ActionResult.ok("ate " + def.get().name() + ", healed " + healed);
    }

    @Override
    public synchronized ActionResult drink(int itemId) {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate.get();
        }
        Optional<ItemDefinition> def = itemDefinitionInternal(itemId);
        if (def.isEmpty() || def.get().prayerRestore() == 0) {
            return ActionResult.fail(ActionFailure.NOT_CONSUMABLE, "item " + itemId + " is not a restore potion");
        }
        if (tick < consumeLockUntilTick) {
            return ActionResult.fail(ActionFailure.BUSY, "still eating/drinking");
        }
        int slot = findSlot(itemId, false);
        if (slot < 0) {
            return ActionResult.fail(ActionFailure.ITEM_NOT_FOUND, "no unnoted " + def.get().name());
        }
        consumeFromSlot(slot);
        int max = level(SkillType.PRAYER);
        int restored = Math.min(def.get().prayerRestore(), Math.max(0, max - prayerPoints));
        prayerPoints += restored;
        consumeLockUntilTick = tick + DRINK_DELAY_TICKS;
        mutated();
        return ActionResult.ok("drank " + def.get().name() + ", restored " + restored);
    }

    @Override
    public synchronized ActionResult setPrayer(Prayer prayer, boolean active) {
        Optional<ActionResult> gate = requireLoggedIn();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (activePrayers.contains(prayer) == active) {
            return ActionResult.fail(ActionFailure.ALREADY_IN_STATE, prayer + " already " + (active ? "on" : "off"));
        }
        if (!active) {
            activePrayers.remove(prayer);
            return ActionResult.ok(prayer + " off");
        }
        if (level(SkillType.PRAYER) < prayer.levelRequired()) {
            return ActionResult.fail(ActionFailure.LEVEL_TOO_LOW, prayer + " needs prayer " + prayer.levelRequired());
        }
        if (prayerPoints == 0) {
            return ActionResult.fail(ActionFailure.MISSING_REQUIREMENT, "no prayer points");
        }
        if (prayer.protection()) {
            activePrayers.removeIf(Prayer::protection);
        }
        activePrayers.add(prayer);
        return ActionResult.ok(prayer + " on");
    }

    @Override
    public synchronized Set<Prayer> activePrayers() {
        return activePrayers.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(activePrayers));
    }

    // ----------------------------------------------------------------- grand exchange

    @Override
    public synchronized ActionResult geBuy(int itemId, long quantity, long maxUnitPrice) {
        Optional<ActionResult> gate = requireGe();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (quantity <= 0 || maxUnitPrice <= 0) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "quantity and price must be > 0");
        }
        Optional<ItemDefinition> def = itemDefinitionInternal(itemId);
        if (def.isEmpty() || !def.get().tradeable() || itemId == COINS_ID) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "item " + itemId + " cannot be bought");
        }
        long price = Math.max(1, def.get().gePrice());
        if (price > maxUnitPrice) {
            return ActionResult.fail(ActionFailure.PRICE_LIMIT_EXCEEDED, def.get().name() + " costs " + price + " > max " + maxUnitPrice);
        }
        long cost;
        try {
            cost = Math.multiplyExact(price, quantity);
        } catch (ArithmeticException e) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "order value overflows");
        }
        long coins = inventoryCount(COINS_ID);
        if (coins < cost) {
            return ActionResult.fail(ActionFailure.INSUFFICIENT_FUNDS, "need " + cost + " coins in inventory, have " + coins);
        }
        if (bank.getOrDefault(itemId, 0L) + quantity > MAX_STACK) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "bank stack limit exceeded");
        }
        removeInventory(COINS_ID, cost, false);
        bank.merge(itemId, quantity, Long::sum);
        mutated();
        return ActionResult.ok("bought " + quantity + " " + def.get().name() + " for " + cost + " (collected to bank)");
    }

    @Override
    public synchronized ActionResult geSell(int itemId, long quantity, long minUnitPrice) {
        Optional<ActionResult> gate = requireGe();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (quantity <= 0 || minUnitPrice < 0) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "quantity must be > 0 and price >= 0");
        }
        Optional<ItemDefinition> def = itemDefinitionInternal(itemId);
        if (def.isEmpty() || !def.get().tradeable() || itemId == COINS_ID) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "item " + itemId + " cannot be sold");
        }
        long have = inventoryCount(itemId);
        if (have < quantity) {
            return ActionResult.fail(ActionFailure.INSUFFICIENT_QUANTITY, "have " + have + ", asked " + quantity);
        }
        long price = def.get().gePrice();
        if (price < minUnitPrice) {
            return ActionResult.fail(ActionFailure.PRICE_LIMIT_EXCEEDED, def.get().name() + " sells for " + price + " < min " + minUnitPrice);
        }
        long proceeds = price * quantity;
        long existingCoins = inventoryCount(COINS_ID);
        if (existingCoins + proceeds > MAX_STACK) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "coin stack limit exceeded");
        }
        GameItem[] backup = inventory.clone();
        removeInventory(itemId, quantity, true);
        if (proceeds > 0) {
            ItemDefinition coinsDef = definitionOrThrow(COINS_ID);
            if (!canAdd(coinsDef, proceeds, false)) {
                System.arraycopy(backup, 0, inventory, 0, INVENTORY_SIZE);
                return ActionResult.fail(ActionFailure.INVENTORY_FULL, "no slot for coins");
            }
            addInventory(coinsDef, proceeds, false);
        }
        mutated();
        return ActionResult.ok("sold " + quantity + " " + def.get().name() + " for " + proceeds);
    }

    @Override
    public synchronized OptionalLong gePrice(int itemId) {
        return itemDefinitionInternal(itemId).filter(ItemDefinition::tradeable)
                .map(d -> OptionalLong.of(d.gePrice())).orElse(OptionalLong.empty());
    }

    @Override
    public synchronized OptionalInt membershipDaysRemaining() {
        return members ? membershipDays : OptionalInt.empty();
    }

    // ----------------------------------------------------------------- economy

    @Override
    public synchronized long netWorth() {
        return computeNetWorth();
    }

    @Override
    public synchronized long sessionProfit() {
        return computeNetWorth() - startNetWorth;
    }

    @Override
    public synchronized Optional<ItemDefinition> itemDefinition(int itemId) {
        return itemDefinitionInternal(itemId);
    }

    // ----------------------------------------------------------------- humanization hooks

    @Override
    public synchronized ActionResult nudgeCamera(int yawDelta, int pitchDelta) {
        Optional<ActionResult> gate = requireLoggedIn();
        if (gate.isPresent()) {
            return gate.get();
        }
        cameraYaw = Math.floorMod(cameraYaw + yawDelta, 2048);
        cameraPitch = Math.max(128, Math.min(383, cameraPitch + pitchDelta));
        return ActionResult.ok("camera " + cameraYaw + "/" + cameraPitch);
    }

    @Override
    public synchronized ActionResult nudgeMouse(int dx, int dy) {
        mouseX = Math.max(0, Math.min(765, mouseX + dx));
        mouseY = Math.max(0, Math.min(503, mouseY + dy));
        return ActionResult.ok("mouse " + mouseX + "," + mouseY);
    }

    // ----------------------------------------------------------------- chat

    @Override
    public synchronized List<ChatMessage> recentChat(int max) {
        if (max <= 0) {
            return List.of();
        }
        List<ChatMessage> all = new ArrayList<>(chat);
        return List.copyOf(all.subList(Math.max(0, all.size() - max), all.size()));
    }

    @Override
    public synchronized ActionResult sendChat(String text) {
        Optional<ActionResult> gate = requireLoggedIn();
        if (gate.isPresent()) {
            return gate.get();
        }
        if (text == null || text.isBlank() || text.length() > 80) {
            return ActionResult.fail(ActionFailure.INVALID_ARGUMENT, "chat must be 1..80 characters");
        }
        appendChat(new ChatMessage(ChatMessage.ChatType.PUBLIC, playerName, text, tick));
        return ActionResult.ok();
    }

    // ================================================================= tick processing

    private void processRespawnsAndDespawns() {
        for (SimNpc n : npcs) {
            if (n.dead() && tick >= n.respawnAtTick) {
                n.respawnAtTick = -1;
                n.hp = n.spawn.maxHp();
                n.location = n.spawn.spawn();
                n.targetingPlayer = false;
            }
        }
        Iterator<SimGround> it = ground.values().iterator();
        while (it.hasNext()) {
            if (it.next().despawnTick() <= tick) {
                it.remove();
            }
        }
    }

    private void processTeleport() {
        if (teleportArrivalTick >= 0 && tick >= teleportArrivalTick) {
            position = teleportDestination;
            teleportArrivalTick = -1;
            teleportDestination = null;
        }
    }

    private void processMovement() {
        boolean ranThisTick = false;
        if (destination != null && teleportArrivalTick < 0) {
            int steps = running && runEnergy100 > 0 ? 2 : 1;
            for (int i = 0; i < steps && destination != null && !position.equals(destination); i++) {
                Optional<WorldPoint> next = nextStep(position, destination);
                if (next.isEmpty()) {
                    destination = null; // stalled against an obstacle: movement ends, callers see !isMoving()
                    break;
                }
                position = next.get();
                if (i == 1) {
                    ranThisTick = true;
                }
            }
            if (destination != null && position.equals(destination)) {
                destination = null;
            }
        }
        if (ranThisTick) {
            runEnergy100 = Math.max(0, runEnergy100 - RUN_DRAIN_PER_TICK);
            if (runEnergy100 == 0) {
                running = false;
            }
        } else {
            runEnergy100 = Math.min(10_000, runEnergy100 + RUN_REGEN_PER_TICK);
        }
    }

    private void processGathering() {
        if (gatherTargetUid < 0) {
            return;
        }
        SimResource r = resources.get(gatherTargetUid);
        if (r == null || r.depleted(tick)) {
            gatherTargetUid = -1;
            return;
        }
        ResourceSpawn s = r.spec;
        if (destination != null) {
            return;
        }
        if (!position.adjacentTo(s.location())) {
            gatherTargetUid = -1; // arrived somewhere that is not adjacent: walk stalled
            return;
        }
        if (tick < nextGatherTick) {
            return;
        }
        nextGatherTick = tick + GATHER_INTERVAL_TICKS;
        ItemDefinition product = definitionOrThrow(s.productItemId());
        if (!canAdd(product, 1, false) || !hasTool(s) || level(s.skill()) < s.levelRequired()) {
            gatherTargetUid = -1;
            return;
        }
        double chance = Math.min(0.95, s.baseSuccess() + (level(s.skill()) - s.levelRequired()) * 0.01);
        if (rng.nextDouble() < chance) {
            addInventory(product, 1, false);
            addXp(s.skill(), Math.round(s.xpPerItem() * 10));
            mutated();
            if (rng.nextDouble() < s.depleteChance()) {
                r.depletedUntilTick = tick + s.respawnTicks();
                gatherTargetUid = -1;
            }
        }
    }

    private void processCombat() {
        if (combatTargetIndex >= 0) {
            SimNpc target = npcs.get(combatTargetIndex);
            if (target.dead()) {
                combatTargetIndex = -1;
            } else if (!position.adjacentTo(target.location)) {
                if (destination == null) {
                    Optional<WorldPoint> approach = adjacentApproachTile(target.location);
                    if (approach.isPresent()) {
                        destination = approach.get();
                    } else {
                        combatTargetIndex = -1;
                    }
                }
            } else if (destination == null && tick >= nextPlayerAttackTick) {
                nextPlayerAttackTick = tick + PLAYER_ATTACK_SPEED_TICKS;
                lastCombatTick = tick;
                target.targetingPlayer = true;
                target.lastEngagedTick = tick;
                if (target.nextAttackTick < tick) {
                    target.nextAttackTick = tick + 1;
                }
                if (rng.nextDouble() < playerHitChance(target)) {
                    damageNpc(target, rng.nextInt(playerMaxHit() + 1));
                }
            }
        }
        for (SimNpc n : npcs) {
            if (n.dead()) {
                continue;
            }
            if (!n.targetingPlayer && n.spawn.aggressive() && n.location.distanceTo(position) <= AGGRESSION_RADIUS) {
                n.targetingPlayer = true;
                n.lastEngagedTick = tick;
                n.nextAttackTick = tick + 1;
            }
            if (!n.targetingPlayer) {
                continue;
            }
            if (combatTargetIndex != n.index && tick - n.lastEngagedTick > NPC_DISENGAGE_TICKS) {
                n.targetingPlayer = false;
                continue;
            }
            if (!n.location.adjacentTo(position)) {
                if (n.location.distanceTo(position) != Integer.MAX_VALUE) {
                    nextStep(n.location, position).filter(p -> !p.equals(position)).ifPresent(p -> n.location = p);
                }
                continue;
            }
            n.lastEngagedTick = tick;
            if (combatTargetIndex < 0) {
                combatTargetIndex = n.index; // auto-retaliate
                nextPlayerAttackTick = Math.max(nextPlayerAttackTick, tick + 1);
            }
            if (tick >= n.nextAttackTick) {
                n.nextAttackTick = tick + n.spawn.attackSpeedTicks();
                lastCombatTick = tick;
                boolean protectedFromMelee = activePrayers.contains(Prayer.PROTECT_FROM_MELEE);
                if (!protectedFromMelee && rng.nextDouble() < npcHitChance(n) && damagePlayer(rng.nextInt(n.spawn.maxHit() + 1))) {
                    return; // player died this tick; combat state was reset
                }
            }
        }
    }

    private void processPrayerDrain() {
        if (activePrayers.isEmpty()) {
            return;
        }
        for (Prayer p : activePrayers) {
            prayerDrainAccumulator += p.drainEffect();
        }
        while (prayerDrainAccumulator >= PRAYER_DRAIN_RESISTANCE && prayerPoints > 0) {
            prayerDrainAccumulator -= PRAYER_DRAIN_RESISTANCE;
            prayerPoints--;
        }
        if (prayerPoints == 0) {
            activePrayers.clear();
            prayerDrainAccumulator = 0;
        }
    }

    private void processRegeneration() {
        if (tick % HP_REGEN_INTERVAL_TICKS == 0 && currentHp < level(SkillType.HITPOINTS)) {
            currentHp++;
        }
    }

    // ================================================================= combat math

    private int playerMaxHit() {
        int effectiveStrength = level(SkillType.STRENGTH) + 8 + (attackStyle == SkillType.STRENGTH ? 3 : 0);
        int strengthBonus = equipmentBonus(ItemDefinition::strengthBonus);
        return (int) Math.floor(0.5 + effectiveStrength * (strengthBonus + 64) / 640.0);
    }

    private double playerHitChance(SimNpc n) {
        double attackRoll = (level(SkillType.ATTACK) + 8 + (attackStyle == SkillType.ATTACK ? 3 : 0)) * (double) (equipmentBonus(ItemDefinition::attackBonus) + 64);
        double defenceRoll = (n.spawn.defenceLevel() + 9) * 64.0;
        return hitChance(attackRoll, defenceRoll);
    }

    private double npcHitChance(SimNpc n) {
        double attackRoll = (n.spawn.attackLevel() + 9) * 64.0;
        double defenceRoll = (level(SkillType.DEFENCE) + 8 + (attackStyle == SkillType.DEFENCE ? 3 : 0)) * (double) (equipmentBonus(ItemDefinition::defenceBonus) + 64);
        return hitChance(attackRoll, defenceRoll);
    }

    private static double hitChance(double attackRoll, double defenceRoll) {
        return attackRoll > defenceRoll
                ? 1 - (defenceRoll + 2) / (2 * (attackRoll + 1))
                : attackRoll / (2 * (defenceRoll + 1));
    }

    private int equipmentBonus(java.util.function.ToIntFunction<ItemDefinition> bonus) {
        int total = 0;
        for (GameItem g : equipment.values()) {
            total += bonus.applyAsInt(definitionOrThrow(g.id()));
        }
        return total;
    }

    private void damageNpc(SimNpc n, int damage) {
        int dealt = Math.min(damage, n.hp);
        n.hp -= dealt;
        if (dealt > 0) {
            addXp(attackStyle, dealt * 40L);
            addXp(SkillType.HITPOINTS, Math.round(dealt * 13.3));
        }
        if (n.hp == 0) {
            n.respawnAtTick = tick + n.spawn.respawnTicks();
            n.targetingPlayer = false;
            kills++;
            if (combatTargetIndex == n.index) {
                combatTargetIndex = -1;
            }
            rollDrops(n);
        }
    }

    private void rollDrops(SimNpc n) {
        for (DropEntry d : n.spawn.drops()) {
            if (rng.nextDouble() >= d.chance()) {
                continue;
            }
            int qty = d.minQuantity() + rng.nextInt(d.maxQuantity() - d.minQuantity() + 1);
            ItemDefinition def = definitionOrThrow(d.itemId());
            boolean noted = d.noted() && def.noteable();
            if (def.stackable() || noted) {
                spawnGround(def.stack(qty, noted), n.location);
            } else {
                for (int i = 0; i < qty; i++) {
                    spawnGround(def.stack(1, false), n.location);
                }
            }
        }
    }

    /** Applies damage; returns true if the player died (state is then already reset). */
    private boolean damagePlayer(int damage) {
        currentHp = Math.max(0, currentHp - damage);
        if (currentHp > 0) {
            return false;
        }
        deaths++;
        WorldPoint deathTile = position;
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            if (inventory[i] != null) {
                spawnGround(inventory[i], deathTile);
                inventory[i] = null;
            }
        }
        if (accountMode == AccountMode.HARDCORE_IRONMAN) {
            accountMode = AccountMode.IRONMAN;
        }
        position = respawnPoint;
        destination = null;
        currentHp = level(SkillType.HITPOINTS);
        prayerPoints = level(SkillType.PRAYER);
        activePrayers.clear();
        combatTargetIndex = -1;
        gatherTargetUid = -1;
        bankOpen = false;
        for (SimNpc n : npcs) {
            n.targetingPlayer = false;
        }
        mutated();
        return true;
    }

    // ================================================================= helpers

    private Optional<ActionResult> requireLoggedIn() {
        return loggedIn ? Optional.empty() : Optional.of(ActionResult.fail(ActionFailure.NOT_LOGGED_IN, "not logged in"));
    }

    private Optional<ActionResult> requireActionable() {
        Optional<ActionResult> gate = requireLoggedIn();
        if (gate.isPresent()) {
            return gate;
        }
        if (teleportArrivalTick >= 0) {
            return Optional.of(ActionResult.fail(ActionFailure.BUSY, "teleporting"));
        }
        return Optional.empty();
    }

    private Optional<ActionResult> requireBankOpen() {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate;
        }
        return bankOpen ? Optional.empty() : Optional.of(ActionResult.fail(ActionFailure.BANK_CLOSED, "bank is not open"));
    }

    private Optional<ActionResult> requireGe() {
        Optional<ActionResult> gate = requireActionable();
        if (gate.isPresent()) {
            return gate;
        }
        if (!accountMode.geAllowed()) {
            return Optional.of(ActionResult.fail(ActionFailure.ACCOUNT_RESTRICTED, accountMode + " cannot use the Grand Exchange"));
        }
        if (geArea == null || !geArea.contains(position)) {
            return Optional.of(ActionResult.fail(ActionFailure.OUT_OF_RANGE, "not at the Grand Exchange"));
        }
        return Optional.empty();
    }

    private boolean nearBankInternal() {
        for (Area a : bankAreas) {
            if (a.distanceTo(position) <= BANK_REACH) {
                return true;
            }
        }
        return false;
    }

    private boolean inBounds(WorldPoint p) {
        return p.x() <= maxX && p.y() <= maxY;
    }

    private boolean walkable(WorldPoint p) {
        return inBounds(p) && !blocked.contains(p);
    }

    private boolean isReachableInternal(WorldPoint p) {
        return p.plane() == position.plane() && walkable(p);
    }

    /** Greedy step: diagonal first, then each axis; empty when boxed in. */
    private Optional<WorldPoint> nextStep(WorldPoint from, WorldPoint to) {
        int sx = Integer.signum(to.x() - from.x());
        int sy = Integer.signum(to.y() - from.y());
        if (sx == 0 && sy == 0) {
            return Optional.empty();
        }
        List<int[]> candidates = new ArrayList<>(3);
        candidates.add(new int[]{sx, sy});
        if (sx != 0 && sy != 0) {
            candidates.add(new int[]{sx, 0});
            candidates.add(new int[]{0, sy});
        }
        for (int[] c : candidates) {
            int nx = from.x() + c[0];
            int ny = from.y() + c[1];
            if (nx < 0 || ny < 0) {
                continue;
            }
            WorldPoint p = new WorldPoint(nx, ny, from.plane());
            boolean diagonal = c[0] != 0 && c[1] != 0;
            boolean cornerCut = diagonal && (!walkable(new WorldPoint(from.x() + c[0], from.y(), from.plane()))
                    || !walkable(new WorldPoint(from.x(), from.y() + c[1], from.plane())));
            if (walkable(p) && !cornerCut) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    /** Walkable tile adjacent to {@code target}, closest to the player (ties broken by scan order). */
    private Optional<WorldPoint> adjacentApproachTile(WorldPoint target) {
        WorldPoint best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int nx = target.x() + dx;
                int ny = target.y() + dy;
                if (nx < 0 || ny < 0) {
                    continue;
                }
                WorldPoint p = new WorldPoint(nx, ny, target.plane());
                int d = position.distanceTo(p);
                if (walkable(p) && d < bestDistance) {
                    best = p;
                    bestDistance = d;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private boolean hasTool(ResourceSpawn s) {
        if (s.toolItemIds().isEmpty()) {
            return true;
        }
        for (int tool : s.toolItemIds()) {
            if (inventoryCount(tool) > 0) {
                return true;
            }
            GameItem weapon = equipment.get(EquipmentSlot.WEAPON);
            if (weapon != null && weapon.id() == tool) {
                return true;
            }
        }
        return false;
    }

    private boolean canAdd(ItemDefinition def, long quantity, boolean noted) {
        if (quantity <= 0) {
            return false;
        }
        if (def.stackable() || noted) {
            for (GameItem g : inventory) {
                if (g != null && g.id() == def.id() && g.noted() == noted) {
                    return g.quantity() + quantity <= MAX_STACK;
                }
            }
            return quantity <= MAX_STACK && freeInventorySlots() >= 1;
        }
        return freeInventorySlots() >= quantity;
    }

    /** Caller must have checked {@link #canAdd}. */
    private void addInventory(ItemDefinition def, long quantity, boolean noted) {
        if (def.stackable() || noted) {
            for (int i = 0; i < INVENTORY_SIZE; i++) {
                GameItem g = inventory[i];
                if (g != null && g.id() == def.id() && g.noted() == noted) {
                    inventory[i] = g.withQuantity(g.quantity() + quantity);
                    return;
                }
            }
            inventory[firstFreeSlot()] = def.stack(quantity, noted);
            return;
        }
        for (long n = 0; n < quantity; n++) {
            inventory[firstFreeSlot()] = def.stack(1, false);
        }
    }

    /** Removes exactly {@code quantity}; caller must have checked availability. */
    private void removeInventory(int itemId, long quantity, boolean notedFirst) {
        long remaining = quantity;
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            boolean wantNoted = pass == 0 == notedFirst;
            for (int i = 0; i < INVENTORY_SIZE && remaining > 0; i++) {
                GameItem g = inventory[i];
                if (g == null || g.id() != itemId || g.noted() != wantNoted) {
                    continue;
                }
                long take = Math.min(remaining, g.quantity());
                remaining -= take;
                inventory[i] = take == g.quantity() ? null : g.withQuantity(g.quantity() - take);
            }
        }
        if (remaining > 0) {
            throw new IllegalStateException("removeInventory called without enough items: " + itemId);
        }
    }

    private void consumeFromSlot(int slot) {
        GameItem g = inventory[slot];
        inventory[slot] = g.quantity() > 1 ? g.withQuantity(g.quantity() - 1) : null;
    }

    private int findSlot(int itemId, boolean noted) {
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            GameItem g = inventory[i];
            if (g != null && g.id() == itemId && g.noted() == noted) {
                return i;
            }
        }
        return -1;
    }

    private int firstFreeSlot() {
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            if (inventory[i] == null) {
                return i;
            }
        }
        throw new IllegalStateException("inventory full; canAdd was not checked");
    }

    private void spawnGround(GameItem item, WorldPoint at) {
        long uid = nextGroundUid++;
        ground.put(uid, new SimGround(uid, item, at, tick + GROUND_ITEM_DESPAWN_TICKS));
    }

    private void addXp(SkillType skill, long tenths) {
        long capped = Math.min(Experience.MAX_XP * 10, xpTenths.get(skill) + tenths);
        xpTenths.put(skill, capped);
    }

    private void mutated() {
        stateVersion++;
    }

    private void appendChat(ChatMessage m) {
        chat.addLast(m);
        while (chat.size() > MAX_CHAT_HISTORY) {
            chat.removeFirst();
        }
    }

    private NpcTarget snapshot(SimNpc n) {
        return new NpcTarget(n.index, n.spawn.npcId(), n.spawn.name(), n.spawn.combatLevel(), n.dead() ? 0 : n.hp,
                n.spawn.maxHp(), n.location, n.dead(), n.targetingPlayer, n.spawn.aggressive(), tick);
    }

    private Optional<ItemDefinition> itemDefinitionInternal(int itemId) {
        return Optional.ofNullable(items.get(itemId));
    }

    private ItemDefinition definitionOrThrow(int itemId) {
        ItemDefinition def = items.get(itemId);
        if (def == null) {
            throw new IllegalArgumentException("item " + itemId + " is not in the simulator catalogue");
        }
        return def;
    }

    private long computeNetWorth() {
        long total = 0;
        for (GameItem g : inventory) {
            if (g != null) {
                total += value(g.id(), g.quantity());
            }
        }
        for (Map.Entry<Integer, Long> e : bank.entrySet()) {
            total += value(e.getKey(), e.getValue());
        }
        for (GameItem g : equipment.values()) {
            total += value(g.id(), g.quantity());
        }
        return total;
    }

    private long value(int itemId, long quantity) {
        long unit = itemId == COINS_ID ? 1 : definitionOrThrow(itemId).gePrice();
        return unit * quantity;
    }

    // ================================================================= builder

    /** Fluent world builder. Not thread-safe; build once, then share the simulator. */
    public static final class Builder {
        private long seed = 1L;
        private String playerName = "Aeglen";
        private AccountMode accountMode = AccountMode.STANDARD;
        private boolean members = true;
        private OptionalInt membershipDays = OptionalInt.of(30);
        private WorldPoint start = new WorldPoint(3222, 3218, 0);
        private WorldPoint respawnPoint = new WorldPoint(3222, 3218, 0);
        private int maxX = 16_383;
        private int maxY = 16_383;
        private final Map<Integer, ItemDefinition> items = new HashMap<>();
        private final EnumMap<SkillType, Integer> levels = new EnumMap<>(SkillType.class);
        private final List<GameItem> inventory = new ArrayList<>();
        private final LinkedHashMap<Integer, Long> bank = new LinkedHashMap<>();
        private final EnumMap<EquipmentSlot, Integer> equipment = new EnumMap<>(EquipmentSlot.class);
        private final List<ResourceSpawn> resources = new ArrayList<>();
        private final List<NpcSpawn> npcs = new ArrayList<>();
        private final List<Area> bankAreas = new ArrayList<>();
        private Area geArea;
        private final List<TeleportSpec> teleports = new ArrayList<>();
        private final Set<WorldPoint> blocked = new HashSet<>();

        private Builder() {
        }

        public Builder seed(long value) {
            this.seed = value;
            return this;
        }

        public Builder playerName(String value) {
            if (value == null || value.isBlank() || value.length() > 12) {
                throw new IllegalArgumentException("player name must be 1..12 characters");
            }
            this.playerName = value;
            return this;
        }

        public Builder accountMode(AccountMode value) {
            this.accountMode = java.util.Objects.requireNonNull(value);
            return this;
        }

        public Builder membership(boolean isMember, int daysRemaining) {
            if (daysRemaining < 0) {
                throw new IllegalArgumentException("daysRemaining must be >= 0");
            }
            this.members = isMember;
            this.membershipDays = isMember ? OptionalInt.of(daysRemaining) : OptionalInt.empty();
            return this;
        }

        public Builder start(WorldPoint value) {
            this.start = java.util.Objects.requireNonNull(value);
            return this;
        }

        public Builder respawnPoint(WorldPoint value) {
            this.respawnPoint = java.util.Objects.requireNonNull(value);
            return this;
        }

        public Builder bounds(int maxXInclusive, int maxYInclusive) {
            this.maxX = maxXInclusive;
            this.maxY = maxYInclusive;
            return this;
        }

        public Builder item(ItemDefinition def) {
            items.put(def.id(), def);
            return this;
        }

        public Builder level(SkillType skill, int level) {
            if (level < 1 || level > Experience.MAX_LEVEL) {
                throw new IllegalArgumentException("level must be 1..99");
            }
            levels.put(skill, level);
            return this;
        }

        public Builder inventoryItem(int itemId, long quantity, boolean noted) {
            ItemDefinition def = requireItem(itemId);
            if (!def.stackable() && !noted) {
                for (long i = 0; i < quantity; i++) {
                    inventory.add(def.stack(1, false));
                }
            } else {
                inventory.add(def.stack(quantity, noted));
            }
            return this;
        }

        public Builder bankItem(int itemId, long quantity) {
            requireItem(itemId);
            bank.merge(itemId, quantity, Long::sum);
            return this;
        }

        public Builder equip(int itemId) {
            ItemDefinition def = requireItem(itemId);
            if (!def.equipable()) {
                throw new IllegalArgumentException(def.name() + " is not equipable");
            }
            equipment.put(def.equipSlot(), itemId);
            return this;
        }

        public Builder resource(ResourceSpawn spawn) {
            resources.add(spawn);
            return this;
        }

        public Builder npc(NpcSpawn spawn) {
            npcs.add(spawn);
            return this;
        }

        public Builder bankArea(Area area) {
            bankAreas.add(area);
            return this;
        }

        public Builder geArea(Area area) {
            this.geArea = area;
            return this;
        }

        public Builder teleport(TeleportSpec spec) {
            teleports.add(spec);
            return this;
        }

        public Builder blocked(WorldPoint tile) {
            blocked.add(tile);
            return this;
        }

        public SimulatedServerBotAPI build() {
            if (respawnPoint == null || blocked.contains(respawnPoint)) {
                throw new IllegalArgumentException("respawn point must be walkable");
            }
            return new SimulatedServerBotAPI(this);
        }

        private ItemDefinition requireItem(int itemId) {
            ItemDefinition def = items.get(itemId);
            if (def == null) {
                throw new IllegalArgumentException("register item " + itemId + " before using it");
            }
            return def;
        }
    }
}
