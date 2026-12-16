package se.oscarwiklund.twlan2.backend.service.npc;

import org.junit.jupiter.api.Test;
import se.oscarwiklund.twlan2.backend.domain.BuildingType;

import static org.junit.jupiter.api.Assertions.*;

class CatapultAimTest {

    @Test
    void skilledNpcsAimTheirCatapults() {
        assertNull(NpcMilitary.aim(NpcArchetype.RAIDER, 0.1)); // a weak NPC shoots at random
        assertEquals(BuildingType.WALL, NpcMilitary.aim(NpcArchetype.CONQUEROR, 0.8));
        assertEquals(BuildingType.BARRACKS, NpcMilitary.aim(NpcArchetype.RAIDER, 0.8));
    }
}
