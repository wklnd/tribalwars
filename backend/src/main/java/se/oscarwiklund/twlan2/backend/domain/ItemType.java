package se.oscarwiklund.twlan2.backend.domain;

// Inventory items (Profile > Inventory). The original TWLan has only the menu entry, so these are the live game's kinds
// (forum list "Inventory items"): resource packages for all villages, and permanent boosts of one village. A village
// can carry each boost once; they are stored as bits in Village.itemBoosts (bit = boost) and multiply with its BonusType.
public enum ItemType {
    WELCOME("Inventory welcome package", Category.RESOURCES, 0.10, -1,
            "Welcome to your inventory! This is where you'll find items such as giftable premium features and event buffs.\n\n"),
    RES_1("Resource package (1%)", Category.RESOURCES, 0.01, -1, ""),
    RES_5("Resource package (5%)", Category.RESOURCES, 0.05, -1, ""),
    RES_10("Resource package (10%)", Category.RESOURCES, 0.10, -1, ""),
    RES_25("Resource package (25%)", Category.RESOURCES, 0.25, -1, ""),
    BOOST_POP("Farm expansion", Category.BOOSTS, 0, 0, "Permanently increase the maximum population of the current village by 10%."),
    BOOST_WOOD("Wood production", Category.BOOSTS, 0, 1, "Permanently increase the wood production of the current village by 10%."),
    BOOST_CLAY("Clay production", Category.BOOSTS, 0, 2, "Permanently increase the clay production of the current village by 10%."),
    BOOST_IRON("Iron production", Category.BOOSTS, 0, 3, "Permanently increase the iron production of the current village by 10%."),
    BOOST_ALL("Resource production", Category.BOOSTS, 0, 4, "Permanently increase wood, clay, and iron production of the current village by 3%."),
    BOOST_BARRACKS("Barracks drill", Category.BOOSTS, 0, 5, "Permanently increase recruitment speed in the Barracks by 10% at the current village."),
    BOOST_STABLE("Stable drill", Category.BOOSTS, 0, 6, "Permanently increase recruitment speed in the Stable by 10% at the current village."),
    BOOST_WORKSHOP("Workshop drill", Category.BOOSTS, 0, 7, "Permanently increase recruitment speed in the Workshop by 10% at the current village."),
    BOOST_STORAGE("Storage expansion", Category.BOOSTS, 0, 8, "Permanently increase storage capacity and merchants by 25% at the current village.");

    public enum Category {
        RESOURCES("Resource packages"), BOOSTS("Village boosts");
        public final String label;
        Category(String label) { this.label = label; }
    }

    public final String label;
    public final Category category;
    public final double share;   // resource package: part of the warehouse capacity added to every village
    public final int bit;        // village boost: bit in Village.itemBoosts, -1 for anything else
    public final String text;

    ItemType(String label, Category category, double share, int bit, String text) {
        this.label = label;
        this.category = category;
        this.share = share;
        this.bit = bit;
        this.text = category == Category.RESOURCES
                ? text + "Adds " + Math.round(share * 100) + "% of your Warehouse capacity in resources to all of your villages."
                : text;
    }

    public static ItemType parse(String code) {
        try { return valueOf(code); } catch (RuntimeException e) { throw new IllegalArgumentException("Unknown item."); }
    }

    public static boolean has(Village v, ItemType boost) {
        return v != null && v.getItemBoosts() != null && (v.getItemBoosts() & (1 << boost.bit)) != 0;
    }

    // ---- effects of the boosts a village carries (1 = none); BonusType's *Factor helpers multiply these in --------------

    public static double production(Village v, BuildingType producer) {
        double f = has(v, BOOST_ALL) ? 1.03 : 1.0;
        if (producer == BuildingType.TIMBER_CAMP && has(v, BOOST_WOOD)
                || producer == BuildingType.CLAY_PIT && has(v, BOOST_CLAY)
                || producer == BuildingType.IRON_MINE && has(v, BOOST_IRON)) f *= 1.1;
        return f;
    }

    public static double capacity(Village v) { return has(v, BOOST_STORAGE) ? 1.25 : 1.0; }

    public static double population(Village v) { return has(v, BOOST_POP) ? 1.1 : 1.0; }

    public static double recruitTime(Village v, BuildingType building) {
        boolean on = building == BuildingType.BARRACKS && has(v, BOOST_BARRACKS)
                || building == BuildingType.STABLE && has(v, BOOST_STABLE)
                || building == BuildingType.WORKSHOP && has(v, BOOST_WORKSHOP);
        return on ? 1 / 1.1 : 1.0;
    }
}
