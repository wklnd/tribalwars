package se.oscarwiklund.twlan2.backend.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import se.oscarwiklund.twlan2.backend.service.InventoryService;

class ItemTypeTest {

    private static Village village(Integer bonus, ItemType... boosts) {
        Village v = new Village();
        v.setWorld(new World());
        v.setBonusCode(bonus);
        int bits = 0;
        for (ItemType b : boosts) bits |= 1 << b.bit;
        v.setItemBoosts(bits);
        return v;
    }

    @Test
    void boostBitsAreUnique() {
        Set<Integer> bits = new HashSet<>();
        for (ItemType t : ItemType.values()) if (t.bit >= 0) assertTrue(bits.add(t.bit), t.name());
        assertEquals(9, bits.size());
    }

    @Test
    void boostsMultiplyWithTheVillageBonus() {
        Village v = village(BonusType.WOOD.code, ItemType.BOOST_WOOD, ItemType.BOOST_ALL);
        assertEquals(2.0 * 1.1 * 1.03, BonusType.productionFactor(v, BuildingType.TIMBER_CAMP), 1e-9);
        assertEquals(1.03, BonusType.productionFactor(v, BuildingType.CLAY_PIT), 1e-9);

        Village s = village(BonusType.STORAGE.code, ItemType.BOOST_STORAGE, ItemType.BOOST_POP, ItemType.BOOST_STABLE);
        assertEquals(1.5 * 1.25, BonusType.capacityFactor(s), 1e-9);
        assertEquals(1.5 * 1.25, BonusType.merchantFactor(s), 1e-9);
        assertEquals(1.1, BonusType.populationFactor(s), 1e-9);
        assertEquals(1 / 1.1, BonusType.recruitTimeFactor(s, BuildingType.STABLE), 1e-9);
        assertEquals(1.0, BonusType.recruitTimeFactor(s, BuildingType.BARRACKS), 1e-9);

        assertEquals(1.0, BonusType.capacityFactor(new Village()), 1e-9); // no boosts (null column)
    }

    @Test
    void resourcePackagesDescribeTheirShare() {
        assertTrue(ItemType.WELCOME.text.endsWith("Adds 10% of your Warehouse capacity in resources to all of your villages."));
        assertEquals(InventoryService.DAYS, InventoryService.REWARDS.size());
    }
}
