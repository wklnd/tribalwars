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

// The NPC market sweep reads outside the game lock and fills each offer under it: a fair offer of a real player is
// still filled by an NPC village's merchants (and the offer is gone), an unfair one is left alone.
@SpringBootTest
@Transactional
class NpcMarketFillTest {

    @Autowired WorldService worlds;
    @Autowired WorldRepository worldRepository;
    @Autowired AccountRepository accounts;
    @Autowired VillageRepository villages;
    @Autowired MarketOfferRepository offers;
    @Autowired TransportRepository transports;
    @Autowired NpcMarketService npcMarket;

    private Account account(String name, boolean npc) {
        Account a = new Account();
        a.setUsername(name + "-" + System.nanoTime());
        a.setPasswordHash("x");
        a.setNpc(npc);
        return accounts.save(a);
    }

    private MarketOffer offer(Village v, int sell, int buy) {
        MarketOffer o = new MarketOffer();
        o.setWorldId(v.getWorld().getId());
        o.setVillageId(v.getId());
        o.setSellResource(Resource.WOOD);
        o.setSellAmount(sell);
        o.setBuyResource(Resource.CLAY);
        o.setBuyAmount(buy);
        o.setRemaining(1);
        o.setCreatedAt(Instant.now().minusSeconds(60));
        o.setExpiresAt(Instant.now().plusSeconds(3600));
        return offers.save(o);
    }

    @Test
    void anNpcFillsAFairPlayerOfferButNotAnUnfairOne() {
        World world = worlds.createWorld("npc-market-fill-test", 1);
        world.getSettings().put("npcRhythm", "false"); // NPCs always online
        worldRepository.save(world);
        Village player = worlds.joinWorld(world, account("trader", false));
        worlds.joinWorld(world, account("npc-trader", true));

        MarketOffer fair = offer(player, 1000, 1000);
        MarketOffer unfair = offer(player, 1000, 2000);
        for (int i = 0; i < 200 && offers.findById(fair.getId()).isPresent(); i++) npcMarket.tick(); // a 15% draw per sweep

        assertTrue(offers.findById(fair.getId()).isEmpty(), "the fair offer was taken");
        assertTrue(offers.findById(unfair.getId()).isPresent(), "the unfair offer is left alone");
        List<Transport> toPlayer = transports.findByTargetVillageId(player.getId());
        assertEquals(1, toPlayer.size());
        assertTrue(villages.findById(toPlayer.get(0).getOriginVillageId()).orElseThrow().getOwner().isNpc(), "an NPC village sends the clay");
        assertEquals(1000, toPlayer.get(0).getOutClay());
    }
}
