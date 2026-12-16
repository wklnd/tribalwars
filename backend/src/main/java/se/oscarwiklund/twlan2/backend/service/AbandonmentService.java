package se.oscarwiklund.twlan2.backend.service;

import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.domain.OwnerType;
import se.oscarwiklund.twlan2.backend.domain.ServerUptime;
import se.oscarwiklund.twlan2.backend.domain.Village;
import se.oscarwiklund.twlan2.backend.domain.World;
import se.oscarwiklund.twlan2.backend.repo.ServerUptimeRepository;
import se.oscarwiklund.twlan2.backend.repo.VillageRepository;
import se.oscarwiklund.twlan2.backend.repo.WorldRepository;
import se.oscarwiklund.twlan2.backend.service.npc.NpcRetirement;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

// World "leftVillagesGrow": a real account that hasn't been used for that many real-world minutes (lastLoginAt: a
// login, or any request with its token, see AuthService.resolve) loses its
// villages to the barbarians (user's chosen design, not a passive NPC-style build-up loop, since the original's
// exact behaviour is compiled and not discoverable). 0/unset disables the sweep for that world.
// NPC accounts follow their own, unrelated clock: NpcRetirement decides which ones ever stop playing and when;
// once retired, this same sweep turns their villages barbarian too, regardless of leftVillagesGrow.
// Only time the server was running counts (table server_uptime; time before the first recorded run counts as down),
// so a server that was off for a week doesn't take everybody's villages at the next start. Admins are never swept.
@Service
public class AbandonmentService {

    private final WorldRepository worlds;
    private final VillageRepository villages;
    private final MarketService market;
    private final SupportService support;

    private final GameLock gameLock;
    private final ServerUptimeRepository uptime;
    private Long run; // this run's server_uptime row

    public AbandonmentService(WorldRepository worlds, VillageRepository villages, MarketService market,
                              SupportService support, GameLock gameLock, ServerUptimeRepository uptime) {
        this.uptime = uptime;
        this.support = support;
        this.gameLock = gameLock;
        this.worlds = worlds;
        this.villages = villages;
        this.market = market;
    }

    @Scheduled(fixedDelayString = "${game.abandon-sweep-ms:60000}", initialDelay = 30000)
    @Transactional
    public void sweep() {
        gameLock.holdForTransaction(); // until this sweep has committed
        Instant now = Instant.now();
        ServerUptime current = run == null ? null : uptime.findById(run).orElse(null);
        if (current == null) current = uptime.save(new ServerUptime(now));
        current.setLastSeenAt(now);
        run = current.getId();
        List<ServerUptime> runs = uptime.findAll();
        for (World world : worlds.findAll()) {
            double minutes = WorldSettings.number(world, "leftVillagesGrow");
            for (Village v : villages.findByWorldAndOwnerType(world, OwnerType.PLAYER)) {
                Account owner = v.getOwner();
                if (owner == null) continue;
                boolean abandoned = owner.isNpc()
                        ? NpcRetirement.isRetired(owner, world, now)
                        : minutes > 0 && !owner.isAdmin() && !owner.isOnVacation() && owner.getLastLoginAt() != null
                                && upMinutesSince(runs, owner.getLastLoginAt(), now) >= minutes;
                if (!abandoned) continue;
                market.dropVillage(v.getId()); // its offers go, so nobody trades with an empty village
                support.villageAbandoned(v);
                v.setOwner(null);
                v.setOwnerType(OwnerType.BARBARIAN);
                villages.save(v);
            }
        }
    }

    // Minutes the server was running between since and now.
    static long upMinutesSince(List<ServerUptime> runs, Instant since, Instant now) {
        long seconds = 0;
        for (ServerUptime r : runs) {
            Instant from = r.getStartedAt().isAfter(since) ? r.getStartedAt() : since;
            Instant to = r.getLastSeenAt().isBefore(now) ? r.getLastSeenAt() : now;
            if (to.isAfter(from)) seconds += Duration.between(from, to).toSeconds();
        }
        return seconds / 60;
    }
}
