package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The NPC market sweep reads in one transaction and fills each offer in its own, under the game lock. Not @Transactional,
// so those transactions really commit: a fair offer of a real player is filled by an NPC village's merchants and is gone
// from the database, an unfair one is left alone.
@SpringBootTest
class NpcMarketFillTest {

    @Autowired WorldService worlds;
    @Autowired WorldRepository worldRepository;
    @Autowired AdminService admin;
    @Autowired AccountRepository accounts;
    @Autowired MarketOfferRepository offers;
    @Autowired TransportRepository transports;
    @Autowired NpcMarketService npcMarket;
    @Autowired BuildingRepository buildings;
    @Autowired VillageRepository villages;

    private World world;

    @AfterEach
    void deleteWorld() {
        if (world != null) admin.deleteWorld(world.getId());
    }

    private Account account(String name, boolean npc) {
        Account a = new Account();
        a.setUsername(name + "-" + System.nanoTime());
        a.setPasswordHash("x");
        a.setNpc(npc);
        return accounts.save(a);
    }

    private MarketOffer offer(Village v, int sell, int buy) {
        MarketOffer o = new MarketOffer();
        o.setWorldId(world.getId());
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
        world = worlds.createWorld("npc-market-fill-test", 1);
        world.getSettings().put("npcRhythm", "false"); // NPCs always online
        world = worldRepository.save(world);
        Village player = worlds.joinWorld(world, account("trader", false));
        Village npc = worlds.joinWorld(world, account("npc-trader", true));
        // the NPC pays with its own merchants and clay
        Building market = buildings.findByVillageAndType(npc, BuildingType.MARKET).orElseGet(() -> {
            Building b = new Building();
            b.setVillage(npc);
            b.setType(BuildingType.MARKET);
            return b;
        });
        market.setLevel(1);
        buildings.save(market);
        npc.setClay(1500);
        // wood is what it has most of, so its own random offers (NpcMarketService.post) never sell the clay it pays with
        npc.setWood(5000);
        npc.setIron(0);
        villages.save(npc);

        MarketOffer fair = offer(player, 1000, 1000);
        MarketOffer unfair = offer(player, 1000, 2000);
        for (int i = 0; i < 200 && offers.findById(fair.getId()).isPresent(); i++) {
            npcMarket.tick(); // a 15% draw per sweep
            Village n = villages.findById(npc.getId()).orElseThrow(); // (its own offers may have taken its clay)
            n.setClay(1500);
            villages.save(n);
        }

        assertTrue(offers.findById(fair.getId()).isEmpty(), "the fair offer was taken");
        assertTrue(offers.findById(unfair.getId()).isPresent(), "the unfair offer is left alone");
        List<Transport> toPlayer = transports.findByTargetVillageId(player.getId());
        assertEquals(1, toPlayer.size());
        assertEquals(npc.getId(), toPlayer.get(0).getOriginVillageId()); // the world's only NPC village
        assertEquals(1000, toPlayer.get(0).getOutClay());
        assertEquals(1000, toPlayer.get(0).getBackWood()); // the NPC's merchants bring the offered wood home
    }
}
