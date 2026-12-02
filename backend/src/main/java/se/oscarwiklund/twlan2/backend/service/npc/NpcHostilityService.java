package se.oscarwiklund.twlan2.backend.service.npc;

import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;
import se.oscarwiklund.twlan2.backend.repo.NpcHostilityRepository;
import se.oscarwiklund.twlan2.backend.repo.TribeMemberRepository;
import se.oscarwiklund.twlan2.backend.service.WorldSettings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

// How hostile each NPC is toward other accounts (players and NPCs). Hidden from players; fades over time.
@Service
public class NpcHostilityService {

    public static final double WATCH = 1, RAID = 3, CONQUER = 6, MAX = 10;
    // below this a row is forgotten
    static final double FORGET = 0.05;

    static final double SCOUTED = 0.3, REPELLED = 0.7, BEATEN = 1.5, CONQUERED = 5;

    private final NpcHostilityRepository rows;
    private final NpcProfiles profiles;
    private final TribeMemberRepository members;
    private final AccountRepository accounts;

    public NpcHostilityService(NpcHostilityRepository rows, NpcProfiles profiles, TribeMemberRepository members, AccountRepository accounts) {
        this.rows = rows;
        this.profiles = profiles;
        this.members = members;
        this.accounts = accounts;
    }

    public NpcArchetype.Traits traitsOf(Account npc) {
        return NpcArchetype.parse(profiles.profileOf(npc).getArchetype()).traits(npc.getId());
    }

    // Shares = part of each side's troops that died. A cautious NPC is calmed by losses, a stubborn one angered.
    @Transactional
    public void onBattle(World world, Account attacker, Account defender, boolean scoutsOnly, boolean attackerWon, boolean conquered,
                         double attackerLossShare, double defenderLossShare) {
        if (world == null || attacker == null || defender == null || attacker.getId().equals(defender.getId())) return;
        double base = scoutsOnly ? SCOUTED : conquered ? CONQUERED : attackerWon ? BEATEN : REPELLED;
        if (defender.isNpc()) {
            NpcArchetype.Traits t = traitsOf(defender);
            raise(world, defender, attacker, base * t.retaliation() * (1 - t.caution() * defenderLossShare));
            members.findByWorldIdAndAccountId(world.getId(), defender.getId()).ifPresent(mine -> {
                for (TribeMember m : members.findByTribeId(mine.getTribeId())) {
                    if (m.getAccountId().equals(defender.getId()) || m.getAccountId().equals(attacker.getId())) continue;
                    accounts.findById(m.getAccountId()).filter(Account::isNpc)
                            .ifPresent(mate -> raise(world, mate, attacker, base * traitsOf(mate).loyalty()));
                }
            });
        }
        if (attacker.isNpc() && !scoutsOnly && attackerLossShare > 0) {
            raise(world, attacker, defender, 2 * attackerLossShare * (1 - 2 * traitsOf(attacker).caution()));
        }
    }

    // Halves every `halfLifeHours` world hours (real time x world speed, speed counted up to 50).
    public static double decayed(double score, Instant updatedAt, double worldSpeed, double halfLifeHours, Instant now) {
        double hours = Duration.between(updatedAt, now).toMillis() / 3_600_000.0 * Math.min(50, Math.max(1, worldSpeed));
        return score * Math.pow(0.5, Math.max(0, hours) / Math.max(1, halfLifeHours));
    }

    static double current(NpcHostility h, World world, Instant now) {
        return decayed(h.getScore(), h.getUpdatedAt(), world.getSpeed(), WorldSettings.number(world, "npcGrudgeHalfLifeHours"), now);
    }

    @Transactional
    public double raise(World world, Account npc, Account target, double amount) {
        if (world == null || npc == null || target == null || !npc.isNpc() || npc.getId().equals(target.getId()) || amount == 0) return 0;
        Instant now = Instant.now();
        NpcHostility h = rows.findByAccountIdAndEnemyAccountId(npc.getId(), target.getId()).orElse(null);
        double before = h == null ? 0 : current(h, world, now);
        double after = Math.max(0, Math.min(MAX, before + amount));
        if (h == null) {
            if (after < FORGET) return 0;
            h = new NpcHostility();
            h.setWorldId(world.getId());
            h.setAccountId(npc.getId());
            h.setEnemyAccountId(target.getId());
        }
        h.setScore(after);
        h.setUpdatedAt(now);
        rows.save(h);
        return after;
    }

    @Transactional(readOnly = true)
    public double of(World world, Account npc, Account target) {
        return rows.findByAccountIdAndEnemyAccountId(npc.getId(), target.getId()).map(h -> current(h, world, Instant.now())).orElse(0.0);
    }

    // npc id -> target id -> score
    @Transactional(readOnly = true)
    public Map<Long, Map<Long, Double>> byNpc(World world) {
        Instant now = Instant.now();
        Map<Long, Map<Long, Double>> out = new HashMap<>();
        for (NpcHostility h : rows.findByWorldId(world.getId())) {
            double s = current(h, world, now);
            if (s >= FORGET) out.computeIfAbsent(h.getAccountId(), k -> new HashMap<>()).put(h.getEnemyAccountId(), s);
        }
        return out;
    }

    // Hostility toward protected accounts does not fade; faded rows are dropped.
    @Transactional
    public void settle(World world, Set<Long> protectedIds) {
        Instant now = Instant.now();
        for (NpcHostility h : rows.findByWorldId(world.getId())) {
            double s = current(h, world, now);
            if (protectedIds.contains(h.getEnemyAccountId())) {
                h.setUpdatedAt(now);
            } else if (s < FORGET) {
                rows.delete(h);
            }
        }
    }
}
