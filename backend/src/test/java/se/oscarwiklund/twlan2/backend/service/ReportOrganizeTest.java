package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Renaming, folders, public links and forwarding of reports.
@SpringBootTest
@Transactional
class ReportOrganizeTest {

    @Autowired WorldService worlds;
    @Autowired AccountRepository accounts;
    @Autowired CombatReportRepository reports;
    @Autowired ReportStateService state;

    private Account account(String name) {
        Account a = new Account();
        a.setUsername(name + System.nanoTime() % 100000);
        a.setPasswordHash("x");
        return accounts.save(a);
    }

    @Test
    void aPlayerOrganisesAndSharesTheirReports() {
        World world = worlds.createWorld("report-organize", 1);
        Account me = account("writer"), friend = account("reader");
        worlds.joinWorld(world, me);
        worlds.joinWorld(world, friend);
        CombatReport r = new CombatReport();
        r.setWorldId(world.getId());
        r.setAccountId(me.getId());
        r.setAttackerVillageName("A");
        r.setDefenderVillageName("B");
        r.setOccurredAt(Instant.now());
        r.getDetail().put("luck", 5);
        r = reports.save(r);
        Long id = r.getId(), w = world.getId();

        assertEquals("Big win", state.rename(me.getId(), w, id, " Big win ").titles().get(id));
        assertNull(state.rename(me.getId(), w, id, "").titles().get(id));

        var s = state.createFolder(me.getId(), w, "Farms");
        Long folder = s.folders().get(0).id();
        assertThrows(IllegalArgumentException.class, () -> state.createFolder(me.getId(), w, "farms"));
        assertEquals(folder, state.move(me.getId(), w, List.of(id), folder).folderOf().get(id));
        assertNull(state.deleteFolder(me.getId(), w, folder).folderOf().get(id));

        String token = state.publish(me.getId(), w, List.of(id), true).publicTokens().get(id);
        assertNotNull(token);
        assertEquals(id, state.publicReport(token).orElseThrow().getId());
        state.publish(me.getId(), w, List.of(id), false);
        assertTrue(state.publicReport(token).isEmpty());

        assertEquals(1, state.forward(me, world, List.of(id), friend.getUsername()));
        var theirs = reports.findByWorldIdAndAccountIdOrderByOccurredAtDesc(w, friend.getId());
        assertEquals(1, theirs.size());
        assertEquals(5, theirs.get(0).getDetail().get("luck"));
        assertEquals(me.getUsername(), state.state(friend.getId(), w).forwardedFrom().get(theirs.get(0).getId()));
        assertThrows(IllegalArgumentException.class, () -> state.forward(me, world, List.of(id), me.getUsername()));
        // someone else's report can't be renamed: nothing happens
        assertNull(state.rename(friend.getId(), w, id, "mine now").titles().get(id));
    }
}
