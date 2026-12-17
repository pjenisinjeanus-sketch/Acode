package com.aeglen.aio.adapter;

import com.aeglen.aio.data.AccountMode;
import com.aeglen.aio.data.Area;
import com.aeglen.aio.data.EquipmentSlot;
import com.aeglen.aio.data.GameItem;
import com.aeglen.aio.data.ItemDefinition;
import com.aeglen.aio.data.SkillType;
import com.aeglen.aio.data.TeleportSpec;
import com.aeglen.aio.data.WorldPoint;

import java.util.List;

/**
 * Ready-made simulated worlds that match {@code profiles/sample-profile.json}: Draynor
 * willows and bank, Lumbridge cows, the Grand Exchange, tablets and a POH nexus route.
 */
public final class SimulatedWorlds {

    /** Item ids used by the default world and the sample profile. */
    public static final class Items {
        public static final int COINS = 995;
        public static final int LOGS = 1511;
        public static final int OAK_LOGS = 1521;
        public static final int WILLOW_LOGS = 1519;
        public static final int BRONZE_AXE = 1351;
        public static final int RUNE_AXE = 1359;
        public static final int SHRIMPS = 315;
        public static final int LOBSTER = 379;
        public static final int PRAYER_POTION = 2434;
        public static final int BONES = 526;
        public static final int COWHIDE = 1739;
        public static final int RAW_BEEF = 2132;
        public static final int CLUE_SCROLL_EASY = 2677;
        public static final int IRON_SCIMITAR = 1323;
        public static final int LEATHER_BODY = 1129;
        public static final int LEATHER_BOOTS = 1061;
        public static final int VARROCK_TELEPORT_TAB = 8007;
        public static final int TELEPORT_TO_HOUSE_TAB = 8013;
        public static final int AIR_RUNE = 556;
        public static final int LAW_RUNE = 563;

        private Items() {
        }
    }

    public static final Area DRAYNOR_BANK = new Area(3092, 3240, 3097, 3246, 0);
    public static final Area DRAYNOR_WILLOWS = new Area(3081, 3225, 3091, 3239, 0);
    public static final Area LUMBRIDGE_COWS = new Area(3253, 3255, 3265, 3297, 0);
    public static final Area LUMBRIDGE_BANK = new Area(3207, 3215, 3210, 3222, 2);
    public static final Area GRAND_EXCHANGE = new Area(3160, 3483, 3170, 3493, 0);
    public static final WorldPoint LUMBRIDGE_SPAWN = new WorldPoint(3222, 3218, 0);
    public static final WorldPoint COW_SAFESPOT = new WorldPoint(3256, 3264, 0);

    private SimulatedWorlds() {
    }

    /** Registers the default item catalogue on a builder. */
    public static SimulatedServerBotAPI.Builder withDefaultCatalogue(SimulatedServerBotAPI.Builder b) {
        return b
                .item(ItemDefinition.basic(Items.COINS, "Coins", true, false, true, 1))
                .item(ItemDefinition.basic(Items.LOGS, "Logs", false, true, true, 40))
                .item(ItemDefinition.basic(Items.OAK_LOGS, "Oak logs", false, true, true, 60))
                .item(ItemDefinition.basic(Items.WILLOW_LOGS, "Willow logs", false, true, true, 25))
                .item(ItemDefinition.equipment(Items.BRONZE_AXE, "Bronze axe", 16, EquipmentSlot.WEAPON, 4, 5, 0))
                .item(ItemDefinition.equipment(Items.RUNE_AXE, "Rune axe", 11_500, EquipmentSlot.WEAPON, 26, 29, 0))
                .item(ItemDefinition.food(Items.SHRIMPS, "Shrimps", 40, 3))
                .item(ItemDefinition.food(Items.LOBSTER, "Lobster", 180, 12))
                .item(new ItemDefinition(Items.PRAYER_POTION, "Prayer potion(4)", false, true, true, 9_000, EquipmentSlot.NONE, 0, 0, 0, 0, 32))
                .item(ItemDefinition.basic(Items.BONES, "Bones", false, true, true, 100))
                .item(ItemDefinition.basic(Items.COWHIDE, "Cowhide", false, true, true, 150))
                .item(ItemDefinition.basic(Items.RAW_BEEF, "Raw beef", false, true, true, 30))
                .item(ItemDefinition.basic(Items.CLUE_SCROLL_EASY, "Clue scroll (easy)", false, false, false, 0))
                .item(ItemDefinition.equipment(Items.IRON_SCIMITAR, "Iron scimitar", 110, EquipmentSlot.WEAPON, 10, 9, 0))
                .item(ItemDefinition.equipment(Items.LEATHER_BODY, "Leather body", 25, EquipmentSlot.BODY, 0, 0, 8))
                .item(ItemDefinition.equipment(Items.LEATHER_BOOTS, "Leather boots", 6, EquipmentSlot.FEET, 0, 0, 1))
                .item(ItemDefinition.basic(Items.VARROCK_TELEPORT_TAB, "Varrock teleport", true, false, true, 600))
                .item(ItemDefinition.basic(Items.TELEPORT_TO_HOUSE_TAB, "Teleport to house", true, false, true, 550))
                .item(ItemDefinition.basic(Items.AIR_RUNE, "Air rune", true, false, true, 5))
                .item(ItemDefinition.basic(Items.LAW_RUNE, "Law rune", true, false, true, 150));
    }

    /**
     * Draynor/Lumbridge starter world. Standard accounts start with 50k coins in the bank;
     * ironmen start without coins or a rune axe (they must earn them).
     */
    public static SimulatedServerBotAPI draynorStarter(long seed, AccountMode mode) {
        SimulatedServerBotAPI.Builder b = withDefaultCatalogue(SimulatedServerBotAPI.builder())
                .seed(seed)
                .accountMode(mode)
                .membership(true, 30)
                .start(DRAYNOR_BANK.centre())
                .respawnPoint(LUMBRIDGE_SPAWN)
                .bankArea(DRAYNOR_BANK)
                .bankArea(LUMBRIDGE_BANK)
                .geArea(GRAND_EXCHANGE)
                .level(SkillType.WOODCUTTING, 35)
                .level(SkillType.ATTACK, 20)
                .level(SkillType.STRENGTH, 20)
                .level(SkillType.DEFENCE, 20)
                .level(SkillType.HITPOINTS, 25)
                .level(SkillType.PRAYER, 43)
                .inventoryItem(Items.BRONZE_AXE, 1, false)
                .equip(Items.LEATHER_BODY)
                .equip(Items.LEATHER_BOOTS)
                .bankItem(Items.LOBSTER, 100)
                .bankItem(Items.SHRIMPS, 200)
                .bankItem(Items.IRON_SCIMITAR, 1)
                .bankItem(Items.PRAYER_POTION, 10)
                .bankItem(Items.VARROCK_TELEPORT_TAB, 10)
                .bankItem(Items.TELEPORT_TO_HOUSE_TAB, 5)
                .bankItem(Items.LOGS, 50);
        if (!mode.ironman()) {
            b.bankItem(Items.COINS, 50_000).bankItem(Items.RUNE_AXE, 1);
        }

        List<Integer> axes = List.of(Items.BRONZE_AXE, Items.RUNE_AXE);
        WorldPoint[] willows = {
                new WorldPoint(3087, 3235, 0), new WorldPoint(3089, 3228, 0),
                new WorldPoint(3084, 3238, 0), new WorldPoint(3085, 3230, 0)};
        for (int i = 0; i < willows.length; i++) {
            b.resource(new SimulatedServerBotAPI.ResourceSpawn(100 + i, 10819, "Willow tree", willows[i], "Chop down",
                    SkillType.WOODCUTTING, 30, 67.5, Items.WILLOW_LOGS, 0.35, 0.125, 14, axes));
            b.blocked(willows[i]); // trees occupy their tile
        }
        b.resource(new SimulatedServerBotAPI.ResourceSpawn(200, 1276, "Tree", new WorldPoint(3092, 3228, 0), "Chop down",
                SkillType.WOODCUTTING, 1, 25.0, Items.LOGS, 0.6, 1.0, 30, axes));
        b.blocked(new WorldPoint(3092, 3228, 0));
        b.resource(new SimulatedServerBotAPI.ResourceSpawn(300, 10820, "Oak tree", new WorldPoint(3094, 3232, 0), "Chop down",
                SkillType.WOODCUTTING, 15, 37.5, Items.OAK_LOGS, 0.45, 0.125, 14, axes));
        b.blocked(new WorldPoint(3094, 3232, 0));

        List<SimulatedServerBotAPI.DropEntry> cowDrops = List.of(
                new SimulatedServerBotAPI.DropEntry(Items.BONES, 1, 1, 1.0, false),
                new SimulatedServerBotAPI.DropEntry(Items.COWHIDE, 1, 1, 1.0, false),
                new SimulatedServerBotAPI.DropEntry(Items.RAW_BEEF, 1, 1, 1.0, false),
                new SimulatedServerBotAPI.DropEntry(Items.CLUE_SCROLL_EASY, 1, 1, 1.0 / 128, false));
        WorldPoint[] cows = {new WorldPoint(3258, 3268, 0), new WorldPoint(3260, 3272, 0), new WorldPoint(3255, 3276, 0)};
        for (WorldPoint cow : cows) {
            b.npc(new SimulatedServerBotAPI.NpcSpawn(2790, "Cow", 2, 8, cow, 1, 1, 1, 4, false, 25, cowDrops));
        }
        // Fence south of the cows: cow pathing cannot cross it, so COW_SAFESPOT behind it is a ranged/magic safespot.
        for (int x = 3253; x <= 3257; x++) {
            b.blocked(new WorldPoint(x, 3265, 0));
        }

        b.teleport(new TeleportSpec("VARROCK_TELEPORT_TAB", "Varrock teleport (tab)", TeleportSpec.TeleportType.TABLET,
                new WorldPoint(3212, 3424, 0), List.of(new GameItem(Items.VARROCK_TELEPORT_TAB, "Varrock teleport", 1, false, true)), true, 3, false));
        b.teleport(new TeleportSpec("POH_NEXUS_LUMBRIDGE", "House portal nexus: Lumbridge", TeleportSpec.TeleportType.POH_PORTAL_NEXUS,
                LUMBRIDGE_SPAWN, List.of(new GameItem(Items.TELEPORT_TO_HOUSE_TAB, "Teleport to house", 1, false, true)), true, 8, true));
        b.teleport(new TeleportSpec("POH_NEXUS_DRAYNOR", "House portal nexus: Draynor Manor", TeleportSpec.TeleportType.POH_PORTAL_NEXUS,
                new WorldPoint(3108, 3352, 0), List.of(new GameItem(Items.TELEPORT_TO_HOUSE_TAB, "Teleport to house", 1, false, true)), true, 8, true));
        return b.build();
    }
}
