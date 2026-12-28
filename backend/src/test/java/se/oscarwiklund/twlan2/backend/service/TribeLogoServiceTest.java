package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.domain.Tribe;
import se.oscarwiklund.twlan2.backend.domain.World;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;
import se.oscarwiklund.twlan2.backend.repo.TribeLogoRepository;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class TribeLogoServiceTest {
    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired TribeService tribes;
    @Autowired TribeLogoRepository logos;

    World world;
    Account founder, member;
    Tribe tribe;

    @BeforeEach
    void setUp() {
        world = worlds.createWorld("logo-test", 1);
        founder = account("logo-founder-");
        member = account("logo-member-");
        worlds.joinWorld(world, founder);
        worlds.joinWorld(world, member);
        tribe = tribes.found(founder, world, "Logo Test", "LOGO");
        tribes.join(member, world, tribe);
    }

    private Account account(String prefix) {
        Account account = new Account();
        account.setUsername(prefix + System.nanoTime());
        account.setPasswordHash("x");
        return accounts.save(account);
    }

    @Test
    void savesReplacesAndRemovesLogo() throws Exception {
        var id = tribe.getId();
        assertTrue(tribes.logo(id, world).isEmpty());
        byte[] input = TribeLogoImagesTest.image("png", 100, 100);
        tribes.updateLogo(founder, world, input);
        var revision = tribes.state(founder, world, 0).tribe().logoRevision();
        assertNotNull(revision);
        assertEquals(revision, tribes.profile(id, member, world).logoRevision());
        assertArrayEquals(TribeLogoImages.validatedPng(input), tribes.logo(id, world).orElseThrow());
        tribes.updateLogo(founder, world, TribeLogoImagesTest.image("jpeg", 150, 100));
        assertNotEquals(revision, tribes.profile(id, member, world).logoRevision());
        tribes.removeLogo(founder, world);
        assertTrue(tribes.logo(id, world).isEmpty());
        assertNull(tribes.profile(id, member, world).logoRevision());
    }

    @Test
    void normalMemberCannotUpload() throws Exception {
        byte[] input = TribeLogoImagesTest.image("png", 20, 20);
        assertThrows(TribeService.TribeException.class, () -> tribes.updateLogo(member, world, input));
    }

    @Test
    void normalMemberCannotRemove() throws Exception {
        tribes.updateLogo(founder, world, TribeLogoImagesTest.image("png", 30, 30));
        assertThrows(TribeService.TribeException.class, () -> tribes.removeLogo(member, world));
    }

    @Test
    void worldIsolationAndDisbandCleanup() throws Exception {
        var otherWorld = worlds.createWorld("other-logo-test", 1);
        tribes.updateLogo(founder, world, TribeLogoImagesTest.image("png", 30, 30));
        assertTrue(tribes.logo(tribe.getId(), otherWorld).isEmpty());
        tribes.disband(founder, world);
        assertFalse(logos.existsById(tribe.getId()));
    }
}
