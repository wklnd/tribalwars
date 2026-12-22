package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;
import se.oscarwiklund.twlan2.backend.repo.BuildingRepository;
import se.oscarwiklund.twlan2.backend.repo.VillageRepository;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

// Applying to a tribe: the player's side of joining, answered by someone with the invite privilege.
@SpringBootTest
@Transactional
class TribeApplicationTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired VillageRepository villages;
    @Autowired TribeService tribes;
    @Autowired BuildingRepository buildings;

    World world;
    Account leader, applicant, other;
    Tribe tribe;

    @BeforeEach
    void setUp() {
        world = worlds.createWorld("apply-test", 1);
        leader = account("leader");
        applicant = account("applicant");
        other = account("other");
        village(leader, 100, 100);
        village(applicant, 103, 100);
        village(other, 106, 100);
        tribe = tribes.found(leader, world, "Wolves", "WLF");
    }

    private Account account(String name) { return account(name, false); }

    private Account account(String name, boolean npc) {
        Account a = new Account();
        a.setNpc(npc);
        a.setUsername(name + "-" + System.nanoTime());
        a.setPasswordHash("x");
        return accounts.save(a);
    }

    private Village village(Account owner, int x, int y) {
        Village v = new Village();
        v.setName(owner.getUsername());
        v.setWorld(world);
        v.setOwner(owner);
        v.setOwnerType(OwnerType.PLAYER);
        v.setX(x);
        v.setY(y);
        v.setResourcesSettledAt(Instant.now());
        return villages.save(v);
    }

    // Gives the account a village whose points come from one headquarters of this level.
    private void withPoints(Account owner, int x, int level) {
        Village v = village(owner, x, 200);
        Building b = new Building();
        b.setVillage(v);
        b.setType(BuildingType.HEADQUARTERS);
        b.setLevel(level);
        buildings.save(b);
    }

    // An NPC-led tribe of five, every member with the same points.
    private Tribe npcTribeOfFive(int level) {
        Account npcLeader = account("npcleader", true);
        withPoints(npcLeader, 300, level);
        Tribe t = tribes.found(npcLeader, world, "Hawks", "HWK");
        for (int i = 0; i < 4; i++) {
            Account m = account("member" + i);
            withPoints(m, 310 + i * 3, level);
            tribes.join(m, world, t);
        }
        tribes.editRecruitment(npcLeader, world, true, "Welcome");
        return t;
    }

    private void open(Tribe t, Account founder) {
        tribes.editRecruitment(founder, world, true, "Tell us about yourself");
    }

    @Test
    void aTribeThatDoesNotAllowApplicationsRefusesThem() {
        assertThrows(TribeService.TribeException.class, () -> tribes.apply(applicant, world, tribe.getId(), "hi"));
        assertFalse(tribes.profile(tribe.getId(), applicant, world).canApply());
    }

    @Test
    void anAcceptedApplicationMakesTheApplicantAMember() {
        open(tribe, leader);
        assertTrue(tribes.profile(tribe.getId(), applicant, world).canApply());
        tribes.apply(applicant, world, tribe.getId(), "Let me in");

        var seen = tribes.state(leader, world, 0).applications();
        assertEquals(1, seen.size());
        assertEquals("Let me in", seen.get(0).text());
        assertEquals(1, tribes.state(applicant, world, 0).myApplications().size());
        assertTrue(tribes.profile(tribe.getId(), applicant, world).applied());

        tribes.acceptApplication(leader, world, seen.get(0).id());
        assertTrue(tribes.tribeOf(applicant, world).isPresent());
        assertTrue(tribes.state(applicant, world, 0).myApplications().isEmpty());
        assertTrue(tribes.state(leader, world, 0).applications().isEmpty());
    }

    @Test
    void aRejectedApplicationIsGoneAndNobodyJoins() {
        open(tribe, leader);
        tribes.apply(applicant, world, tribe.getId(), "please");
        tribes.rejectApplication(leader, world, tribes.state(leader, world, 0).applications().get(0).id());
        assertTrue(tribes.state(leader, world, 0).applications().isEmpty());
        assertTrue(tribes.tribeOf(applicant, world).isEmpty());
        assertTrue(tribes.state(applicant, world, 0).myApplications().isEmpty());
    }

    @Test
    void youCannotApplyTwiceAndCanWithdraw() {
        open(tribe, leader);
        tribes.apply(applicant, world, tribe.getId(), "one");
        assertThrows(TribeService.TribeException.class, () -> tribes.apply(applicant, world, tribe.getId(), "two"));
        tribes.withdrawApplication(applicant, world, tribe.getId());
        assertTrue(tribes.state(leader, world, 0).applications().isEmpty());
        tribes.apply(applicant, world, tribe.getId(), "again");
        assertEquals(1, tribes.state(leader, world, 0).applications().size());
    }

    @Test
    void joiningAnotherTribeClearsTheOtherApplications() {
        Tribe second = tribes.found(other, world, "Ravens", "RVN");
        open(tribe, leader);
        open(second, other);
        tribes.apply(applicant, world, tribe.getId(), "a");
        tribes.apply(applicant, world, second.getId(), "b");

        tribes.acceptApplication(leader, world, tribes.state(leader, world, 0).applications().get(0).id());
        assertTrue(tribes.state(other, world, 0).applications().isEmpty());
    }

    @Test
    void onlyMembersWithTheInvitePrivilegeAnswer() {
        Account plain = account("plain");
        village(plain, 109, 100);
        tribes.join(plain, world, tribe);
        open(tribe, leader);
        tribes.apply(applicant, world, tribe.getId(), "hello");
        Long id = tribes.state(leader, world, 0).applications().get(0).id();

        assertTrue(tribes.state(plain, world, 0).applications().isEmpty());
        assertThrows(TribeService.TribeException.class, () -> tribes.acceptApplication(plain, world, id));
        assertThrows(TribeService.TribeException.class, () -> tribes.rejectApplication(plain, world, id));
        assertEquals(1, tribes.state(leader, world, 0).applications().size());
    }

    @Test
    void aFullTribeTakesNoApplications() {
        open(tribe, leader);
        world.getSettings().put("tribeMemberLimit", "1");
        assertThrows(TribeService.TribeException.class, () -> tribes.apply(applicant, world, tribe.getId(), "hi"));
    }

    @Test
    void anNpcTribeOfFiveAsksForPointsAndPlayersBelowThemAreTurnedAway() {
        // set up everything that carries points before anything reads them (they are cached for a moment)
        Tribe npcTribe = npcTribeOfFive(10);
        withPoints(other, 330, 10);       // as strong as the members
        withPoints(applicant, 340, 1);    // far weaker

        assertTrue(tribes.requiredPoints(world, npcTribe.getId(), null) > 0);
        var weak = tribes.profile(npcTribe.getId(), applicant, world);
        assertFalse(weak.canApply());
        assertTrue(weak.requiredPoints() > weak.yourPoints());
        assertThrows(TribeService.TribeException.class, () -> tribes.apply(applicant, world, npcTribe.getId(), "hi"));

        assertTrue(tribes.profile(npcTribe.getId(), other, world).canApply());
        tribes.apply(other, world, npcTribe.getId(), "hi");
    }

    @Test
    void thePercentageScalesTheRequirementAndZeroSwitchesItOff() {
        Tribe npcTribe = npcTribeOfFive(10);
        int full = tribes.requiredPoints(world, npcTribe.getId(), null);
        assertTrue(full > 0);
        world.getSettings().put("npcTribeRequirementPercent", "50");
        assertEquals(Math.round(full / 2.0), tribes.requiredPoints(world, npcTribe.getId(), null), 1);
        world.getSettings().put("npcTribeRequirementPercent", "0");
        assertEquals(0, tribes.requiredPoints(world, npcTribe.getId(), null));
        world.getSettings().put("npcTribeRequirementPercent", "100");
        world.getSettings().put("npcTribeRequirements", "false");
        assertEquals(0, tribes.requiredPoints(world, npcTribe.getId(), null));
    }

    @Test
    void smallTribesAndPlayerLedTribesAskForNothing() {
        // a player-led tribe of five
        for (int i = 0; i < 4; i++) {
            Account m = account("m" + i);
            withPoints(m, 400 + i * 3, 10);
            tribes.join(m, world, tribe);
        }
        assertEquals(0, tribes.requiredPoints(world, tribe.getId(), null));
        // an NPC-led tribe of four
        Account npcLeader = account("small", true);
        withPoints(npcLeader, 500, 10);
        Tribe small = tribes.found(npcLeader, world, "Foxes", "FOX");
        for (int i = 0; i < 3; i++) {
            Account m = account("s" + i);
            withPoints(m, 510 + i * 3, 10);
            tribes.join(m, world, small);
        }
        assertEquals(0, tribes.requiredPoints(world, small.getId(), null));
    }
}
