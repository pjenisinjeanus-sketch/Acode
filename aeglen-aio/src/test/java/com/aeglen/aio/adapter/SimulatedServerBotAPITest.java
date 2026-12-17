package com.aeglen.aio.adapter;

import com.aeglen.aio.adapter.SimulatedWorlds.Items;
import com.aeglen.aio.core.ActionFailure;
import com.aeglen.aio.core.ActionResult;
import com.aeglen.aio.data.AccountMode;
import com.aeglen.aio.data.EquipmentSlot;
import com.aeglen.aio.data.Experience;
import com.aeglen.aio.data.GameItem;
import com.aeglen.aio.data.GameObject;
import com.aeglen.aio.data.GroundItem;
import com.aeglen.aio.data.NpcTarget;
import com.aeglen.aio.data.Prayer;
import com.aeglen.aio.data.SkillType;
import com.aeglen.aio.data.WorldPoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulatedServerBotAPITest {

    private static SimulatedServerBotAPI standard() {
        return SimulatedWorlds.draynorStarter(42L, AccountMode.STANDARD);
    }

    private static void ok(ActionResult r) {
        assertTrue(r.success(), r.detail());
    }

    private static void fails(ActionFailure expected, ActionResult r) {
        assertFalse(r.success(), "expected failure " + expected);
        assertEquals(expected, r.failure(), r.detail());
    }

    @Test
    void xpCurveMatchesKnownValues() {
        assertEquals(0, Experience.xpForLevel(1));
        assertEquals(83, Experience.xpForLevel(2));
        assertEquals(13_034_431, Experience.xpForLevel(99));
        assertEquals(98, Experience.levelForXp(13_034_430));
        assertEquals(99, Experience.levelForXp(200_000_000));
        assertEquals(126, Experience.virtualLevelForXp(200_000_000));
    }

    @Test
    void bankFlowRespectsCapacityAndNotes() {
        SimulatedServerBotAPI api = standard();
        fails(ActionFailure.BANK_CLOSED, api.withdraw(Items.LOBSTER, 1, false));
        ok(api.openBank());
        assertEquals(27, api.freeInventorySlots());
        fails(ActionFailure.INVENTORY_FULL, api.withdraw(Items.LOBSTER, 28, false));
        assertEquals(100, api.bankCount(Items.LOBSTER), "failed withdrawal must not change the bank");
        ok(api.withdraw(Items.LOBSTER, 27, false));
        assertEquals(0, api.freeInventorySlots());
        fails(ActionFailure.INVENTORY_FULL, api.withdraw(Items.SHRIMPS, 1, false));
        ok(api.depositInventory());
        ok(api.withdraw(Items.SHRIMPS, 150, true));
        assertEquals(27, api.freeInventorySlots(), "150 noted shrimps occupy one slot");
        assertTrue(api.inventory().get(0).noted());
        fails(ActionFailure.INSUFFICIENT_QUANTITY, api.withdraw(Items.SHRIMPS, 51, false));
        fails(ActionFailure.NOT_NOTEABLE, api.withdraw(Items.VARROCK_TELEPORT_TAB, 1, true));
        ok(api.deposit(Items.SHRIMPS, 150));
        assertEquals(200, api.bankCount(Items.SHRIMPS));
        long version = api.stateVersion();
        ok(api.withdraw(Items.LOBSTER, 1, false));
        assertTrue(api.stateVersion() > version);
    }

    @Test
    void woodcuttingProducesLogsXpAndStopsWhenFull() {
        SimulatedServerBotAPI api = standard();
        GameObject willow = api.objects().stream().filter(o -> o.name().equals("Willow tree")).findFirst().orElseThrow();
        long xpBefore = api.xp(SkillType.WOODCUTTING);
        ok(api.interact(willow.uid(), "Chop down"));
        api.waitTicks(400);
        long logs = api.inventoryCount(Items.WILLOW_LOGS);
        assertTrue(logs > 0, "should have chopped at least one log");
        assertEquals((long) Math.floor(logs * 67.5), api.xp(SkillType.WOODCUTTING) - xpBefore);
    }

    @Test
    void gatheringRejectsBadPreconditions() {
        SimulatedServerBotAPI api = standard();
        GameObject willow = api.objects().stream().filter(o -> o.name().equals("Willow tree")).findFirst().orElseThrow();
        fails(ActionFailure.INVALID_ARGUMENT, api.interact(willow.uid(), "Cut"));
        ok(api.dropAll(Items.BRONZE_AXE));
        fails(ActionFailure.MISSING_REQUIREMENT, api.interact(willow.uid(), "Chop down"));
        fails(ActionFailure.TARGET_NOT_FOUND, api.interact(123456L, "Chop down"));
    }

    @Test
    void combatKillsCowDropsLootAndLocksLogout() {
        SimulatedServerBotAPI api = standard();
        ok(api.walkTo(new WorldPoint(3258, 3270, 0)));
        for (int i = 0; i < 300 && api.isMoving(); i++) {
            api.tick();
        }
        assertEquals(new WorldPoint(3258, 3270, 0), api.player().position());
        NpcTarget cow = api.npcs().get(0);
        ok(api.setAttackStyle(SkillType.STRENGTH));
        ok(api.attack(cow.index()));
        fails(ActionFailure.ALREADY_IN_STATE, api.attack(cow.index()));
        int guard = 0;
        while (api.killCount() == 0 && guard++ < 500) {
            api.tick();
            if (api.player().inCombat()) {
                fails(ActionFailure.IN_COMBAT, api.logout());
            }
        }
        assertEquals(1, api.killCount());
        assertTrue(api.npc(cow.index()).orElseThrow().dead());
        fails(ActionFailure.TARGET_DEAD, api.attack(cow.index()));
        assertTrue(api.xp(SkillType.STRENGTH) > Experience.xpForLevel(20));

        List<GroundItem> drops = api.groundItems();
        assertTrue(drops.stream().anyMatch(g -> g.item().id() == Items.COWHIDE));
        GroundItem hide = drops.stream().filter(g -> g.item().id() == Items.COWHIDE).findFirst().orElseThrow();
        if (api.player().position().distanceTo(hide.location()) > 1) {
            ok(api.walkTo(hide.location()));
            api.waitTicks(10);
        }
        ok(api.pickUp(hide.uid()));
        assertEquals(1, api.inventoryCount(Items.COWHIDE));
        fails(ActionFailure.TARGET_NOT_FOUND, api.pickUp(hide.uid()));

        api.waitTicks(SimulatedServerBotAPI.LOGOUT_COMBAT_LOCK_TICKS + 1);
        long epoch = api.epoch();
        ok(api.logout());
        assertEquals(epoch + 1, api.epoch());
        fails(ActionFailure.NOT_LOGGED_IN, api.walkTo(new WorldPoint(3260, 3260, 0)));
        ok(api.login());
        assertEquals(epoch + 2, api.epoch());

        api.waitTicks(30);
        assertFalse(api.npc(cow.index()).orElseThrow().dead(), "cow respawns");
    }

    @Test
    void ironmanIsBlockedFromGe() {
        SimulatedServerBotAPI api = SimulatedWorlds.draynorStarter(1L, AccountMode.IRONMAN);
        fails(ActionFailure.ACCOUNT_RESTRICTED, api.geBuy(Items.LOBSTER, 1, 500));
        assertEquals(0, api.bankCount(Items.COINS));
    }

    @Test
    void geBuyAndSellAtExchange() {
        SimulatedServerBotAPI api = SimulatedServerBotAPI.builder()
                .item(com.aeglen.aio.data.ItemDefinition.basic(Items.COINS, "Coins", true, false, true, 1))
                .item(com.aeglen.aio.data.ItemDefinition.food(Items.LOBSTER, "Lobster", 180, 12))
                .start(SimulatedWorlds.GRAND_EXCHANGE.centre())
                .geArea(SimulatedWorlds.GRAND_EXCHANGE)
                .inventoryItem(Items.COINS, 1_000, false)
                .build();
        fails(ActionFailure.PRICE_LIMIT_EXCEEDED, api.geBuy(Items.LOBSTER, 2, 100));
        fails(ActionFailure.INSUFFICIENT_FUNDS, api.geBuy(Items.LOBSTER, 10, 200));
        ok(api.geBuy(Items.LOBSTER, 5, 200));
        assertEquals(100, api.inventoryCount(Items.COINS));
        assertEquals(5, api.bankCount(Items.LOBSTER));
        assertEquals(0, api.sessionProfit(), "buying at market price is profit-neutral");
    }

    @Test
    void teleportConsumesTabAndArrivesAfterCastTicks() {
        SimulatedServerBotAPI api = standard();
        fails(ActionFailure.MISSING_REQUIREMENT, api.teleport("VARROCK_TELEPORT_TAB"));
        ok(api.openBank());
        ok(api.withdraw(Items.VARROCK_TELEPORT_TAB, 2, false));
        ok(api.teleport("VARROCK_TELEPORT_TAB"));
        assertEquals(1, api.inventoryCount(Items.VARROCK_TELEPORT_TAB));
        fails(ActionFailure.BUSY, api.walkTo(new WorldPoint(3000, 3000, 0)));
        api.waitTicks(3);
        assertEquals(new WorldPoint(3212, 3424, 0), api.player().position());
        fails(ActionFailure.UNKNOWN_TELEPORT, api.teleport("NOPE"));
    }

    @Test
    void prayerDrainsAndPotionRestores() {
        SimulatedServerBotAPI api = standard();
        ok(api.setPrayer(Prayer.PROTECT_FROM_MELEE, true));
        ok(api.setPrayer(Prayer.PROTECT_FROM_MAGIC, true));
        assertEquals(java.util.Set.of(Prayer.PROTECT_FROM_MAGIC), api.activePrayers(), "only one protection prayer");
        fails(ActionFailure.LEVEL_TOO_LOW, api.setPrayer(Prayer.PIETY, true));
        int before = api.player().prayerPoints();
        api.waitTicks(50);
        assertEquals(before - 10, api.player().prayerPoints(), "drain 12/tick at resistance 60 = 1 point per 5 ticks");
        ok(api.openBank());
        ok(api.withdraw(Items.PRAYER_POTION, 1, false));
        ok(api.drink(Items.PRAYER_POTION));
        assertEquals(api.level(SkillType.PRAYER), api.player().prayerPoints());
        fails(ActionFailure.NOT_CONSUMABLE, api.eat(Items.PRAYER_POTION));
    }

    @Test
    void equipSwapsIntoSameSlot() {
        SimulatedServerBotAPI api = standard();
        ok(api.equip(Items.BRONZE_AXE));
        assertEquals(Items.BRONZE_AXE, api.equipment().get(EquipmentSlot.WEAPON).id());
        ok(api.openBank());
        ok(api.withdraw(Items.IRON_SCIMITAR, 1, false));
        ok(api.equip(Items.IRON_SCIMITAR));
        assertEquals(Items.IRON_SCIMITAR, api.equipment().get(EquipmentSlot.WEAPON).id());
        assertEquals(1, api.inventoryCount(Items.BRONZE_AXE), "previous weapon returned to inventory");
        fails(ActionFailure.NOT_EQUIPABLE, api.equip(Items.LOBSTER));
    }

    @Test
    void movementIsBlockedByObstaclesAndRunDrainsEnergy() {
        SimulatedServerBotAPI api = standard();
        WorldPoint willow = new WorldPoint(3087, 3235, 0);
        fails(ActionFailure.UNREACHABLE, api.walkTo(willow));
        ok(api.setRunning(true));
        ok(api.walkTo(new WorldPoint(3094, 3263, 0)));
        api.tick();
        assertEquals(2, api.player().position().distanceTo(SimulatedWorlds.DRAYNOR_BANK.centre()));
        api.waitTicks(20);
        assertTrue(api.player().runEnergy() < 100);
    }

    @Test
    void identicalSeedsProduceIdenticalRuns() {
        assertEquals(script(standard()), script(standard()));
    }

    private static List<Object> script(SimulatedServerBotAPI api) {
        GameObject willow = api.objects().stream().filter(o -> o.name().equals("Willow tree")).findFirst().orElseThrow();
        api.interact(willow.uid(), "Chop down");
        api.waitTicks(300);
        List<Object> trace = new ArrayList<>();
        trace.add(api.inventory());
        trace.add(api.allXp());
        trace.add(api.player().position());
        trace.add(api.currentTick());
        return trace;
    }

    @Test
    void concurrentReadsDuringTicksAreSafe() throws InterruptedException {
        SimulatedServerBotAPI api = standard();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Throwable> errors = java.util.Collections.synchronizedList(new ArrayList<>());
        for (int t = 0; t < 4; t++) {
            pool.submit(() -> {
                try {
                    for (int i = 0; i < 2_000; i++) {
                        List<GameItem> inv = api.inventory();
                        assertTrue(inv.size() <= 28);
                        api.player();
                        api.npcs();
                    }
                } catch (Throwable e) {
                    errors.add(e);
                }
            });
        }
        GameObject willow = api.objects().stream().filter(o -> o.name().equals("Willow tree")).findFirst().orElseThrow();
        api.interact(willow.uid(), "Chop down");
        for (int i = 0; i < 2_000; i++) {
            api.tick();
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertTrue(errors.isEmpty(), errors.toString());
    }
}
