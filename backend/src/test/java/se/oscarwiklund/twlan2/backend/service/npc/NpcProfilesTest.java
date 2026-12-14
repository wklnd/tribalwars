package se.oscarwiklund.twlan2.backend.service.npc;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NpcProfilesTest {

    @Test
    void anAccountAlwaysGetsTheSameDefaults() {
        for (long id = 1; id <= 50; id++) {
            assertEquals(NpcProfiles.defaultArchetype(id), NpcProfiles.defaultArchetype(id));
            assertEquals(NpcProfiles.defaultSkill(id), NpcProfiles.defaultSkill(id), 0);
        }
    }

    @Test
    void everyArchetypeShowsUpAndSkillStaysInRange() {
        Map<NpcArchetype, Integer> seen = new EnumMap<>(NpcArchetype.class);
        for (long id = 1; id <= 600; id++) {
            seen.merge(NpcProfiles.defaultArchetype(id), 1, Integer::sum);
            double s = NpcProfiles.defaultSkill(id);
            assertTrue(s >= 0.35 && s <= 1.0, "skill " + s);
        }
        for (NpcArchetype a : NpcArchetype.values()) assertTrue(seen.getOrDefault(a, 0) > 30, a + " is too rare: " + seen);
    }

    @Test
    void maxSkillScalesTheDefault() {
        for (long id = 1; id <= 200; id++) {
            assertEquals(NpcProfiles.defaultSkill(id), NpcProfiles.defaultSkill(id, 100), 1e-12);
            double s = NpcProfiles.defaultSkill(id, 40);
            assertTrue(s <= 0.4 && s >= 0.35 * 0.4, "skill " + s);
        }
    }

    @Test
    void anAverageNpcPlaysAtThePresetsLevel() {
        assertEquals(0.6, NpcProfiles.effectiveSkill(NpcDifficulty.NORMAL, 0.5), 1e-9);
        assertTrue(NpcProfiles.effectiveSkill(NpcDifficulty.NORMAL, 1.0) > NpcProfiles.effectiveSkill(NpcDifficulty.NORMAL, 0.0));
        assertEquals(1.0, NpcProfiles.effectiveSkill(NpcDifficulty.BRUTAL, 1.0), 1e-9);
    }

    @Test
    void archetypeNamesParseLeniently() {
        assertEquals(NpcArchetype.RAIDER, NpcArchetype.parse(" raider "));
        assertEquals(NpcArchetype.BALANCED, NpcArchetype.parse("nonsense"));
        assertTrue(NpcArchetype.isValid("Turtle"));
        assertFalse(NpcArchetype.isValid("random"));
    }

    @Test
    void harderWorldsGetMoreAggressiveNpcs() {
        Map<NpcArchetype, Integer> passive = new EnumMap<>(NpcArchetype.class), brutal = new EnumMap<>(NpcArchetype.class);
        for (long id = 1; id <= 2000; id++) {
            passive.merge(NpcProfiles.defaultArchetype(id, NpcDifficulty.PASSIVE), 1, Integer::sum);
            brutal.merge(NpcProfiles.defaultArchetype(id, NpcDifficulty.BRUTAL), 1, Integer::sum);
        }
        assertNull(passive.get(NpcArchetype.CONQUEROR));
        assertNull(passive.get(NpcArchetype.RAIDER));
        assertTrue(brutal.get(NpcArchetype.CONQUEROR) > 500, "about 30 %: " + brutal);
    }
}
