package se.oscarwiklund.twlan2.backend.service.npc;

import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;
import se.oscarwiklund.twlan2.backend.repo.NpcHostilityRepository;
import se.oscarwiklund.twlan2.backend.repo.TribeMemberRepository;
import se.oscarwiklund.twlan2.backend.service.MovementService;
import se.oscarwiklund.twlan2.backend.service.TribeService;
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
    private final TribeService tribes;
    // npc id + ":" + attacker id -> when the NPC last fought off that attacker
    private final Map<String, Instant> repelled = new java.util.concurrent.ConcurrentHashMap<>();
    // per world: when neighbours and diplomacy were last counted
    private final Map<Long, Instant> lastTick = new java.util.concurrent.ConcurrentHashMap<>();

    // per world hour: a close neighbour (x territoriality), an Enemy mark between the tribes
    static final double NEIGHBOUR_RATE = 0.1, ENEMY_MARK_RATE = 0.5 / 24;
    static final long TICK_SECONDS = 60;

    public NpcHostilityService(NpcHostilityRepository rows, NpcProfiles profiles, TribeMemberRepository members, AccountRepository accounts,
                               TribeService tribes) {
        this.tribes = tribes;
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
            if (!scoutsOnly && !attackerWon) repelled.put(defender.getId() + ":" + attacker.getId(), Instant.now());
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

    // Whether the NPC fought off an attack of `attacker` within the last world hour.
    public boolean repelledRecently(Long npcId, Long attackerId, double worldSpeed, Instant now) {
        Instant at = repelled.get(npcId + ":" + attackerId);
        return at != null && Duration.between(at, now).toMillis() * Math.min(50, Math.max(1, worldSpeed)) < 3_600_000;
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

    // Once a minute per world: close neighbours and Enemy marks raise hostility, NPC tribes mark (or unmark) Enemy.
    @Transactional
    public void tick(WorldView view) { tick(view, Instant.now()); }

    void tick(WorldView view, Instant now) {
        World world = view.world;
        Instant last = lastTick.get(world.getId());
        if (last != null && Duration.between(last, now).getSeconds() < TICK_SECONDS) return;
        lastTick.put(world.getId(), now);

        Set<Long> protectedIds = new HashSet<>();
        Map<Long, Account> npcs = new HashMap<>();
        for (Village v : view.villages) {
            if (v.getOwner() == null) continue;
            if (v.getOwner().isNpc()) npcs.put(v.getOwner().getId(), v.getOwner());
            else if (MovementService.underProtection(v)) protectedIds.add(v.getOwner().getId());
        }
        if (last != null) {
            double hours = Duration.between(last, now).toMillis() / 3_600_000.0 * Math.min(50, Math.max(1, world.getSpeed()));
            Map<Long, Map<Long, NpcHostility>> byNpc = new HashMap<>();
            for (NpcHostility h : rows.findByWorldId(world.getId())) byNpc.computeIfAbsent(h.getAccountId(), k -> new HashMap<>()).put(h.getEnemyAccountId(), h);
            List<NpcHostility> changed = new ArrayList<>();
            for (Account npc : npcs.values()) {
                NpcArchetype.Traits t = traitsOf(npc);
                Map<Long, Double> add = new HashMap<>();
                Map<Long, Double> cap = new HashMap<>();
                Tribe mine = view.tribeOf(npc);
                if (t.territoriality() > 0) {
                    for (Village own : view.villagesOfOwner(npc.getId())) {
                        for (Village n : view.near(own.getX(), own.getY(), t.territory())) {
                            Account other = n.getOwner();
                            if (other == null || other.getId().equals(npc.getId()) || protectedIds.contains(other.getId())) continue;
                            if (Math.hypot(n.getX() - own.getX(), n.getY() - own.getY()) > t.territory() || peaceful(view, mine, other)) continue;
                            add.put(other.getId(), t.territoriality() * NEIGHBOUR_RATE * hours);
                            cap.put(other.getId(), t.proximityCap());
                        }
                    }
                }
                if (mine != null) {
                    for (Village v : view.villages) {
                        Account other = v.getOwner();
                        if (other == null || other.getId().equals(npc.getId()) || protectedIds.contains(other.getId())) continue;
                        Tribe theirs = view.tribeOf(other);
                        if (theirs == null || theirs.getId().equals(mine.getId()) || peaceful(view, mine, other)) continue;
                        if (view.relation(mine.getId(), theirs.getId()) == TribeRelation.Kind.ENEMY || view.relation(theirs.getId(), mine.getId()) == TribeRelation.Kind.ENEMY) {
                            add.merge(other.getId(), ENEMY_MARK_RATE * hours, (a, b) -> a); // once per account, not per village
                            cap.merge(other.getId(), MAX, Math::max);
                        }
                    }
                }
                for (var e : add.entrySet()) {
                    NpcHostility h = byNpc.computeIfAbsent(npc.getId(), k -> new HashMap<>()).get(e.getKey());
                    double before = h == null ? 0 : current(h, world, now);
                    double after = Math.min(Math.max(before, cap.get(e.getKey())), before + e.getValue());
                    if (after <= before) continue;
                    if (h == null) {
                        h = new NpcHostility();
                        h.setWorldId(world.getId());
                        h.setAccountId(npc.getId());
                        h.setEnemyAccountId(e.getKey());
                        byNpc.get(npc.getId()).put(e.getKey(), h);
                    }
                    h.setScore(after);
                    h.setUpdatedAt(now);
                    changed.add(h);
                }
            }
            rows.saveAll(changed);
        }
        settle(world, protectedIds);
        markEnemies(view, npcs.values());
    }

    // A pact (NAP/partner) of the NPC's tribe, or the same tribe: no hostility from neighbours or marks.
    private static boolean peaceful(WorldView view, Tribe mine, Account other) {
        Tribe theirs = view.tribeOf(other);
        if (mine == null || theirs == null) return false;
        if (mine.getId().equals(theirs.getId())) return true;
        TribeRelation.Kind k = view.relation(mine.getId(), theirs.getId());
        return k == TribeRelation.Kind.NAP || k == TribeRelation.Kind.PARTNER;
    }

    // An NPC-ruled tribe marks a players' tribe Enemy when its NPCs are on average at RAID toward its players, and drops
    // the mark when they calm down below WATCH.
    private void markEnemies(WorldView view, Collection<Account> npcs) {
        Map<Long, Map<Long, Double>> scores = byNpc(view.world);
        Map<Long, List<Account>> npcsByTribe = new HashMap<>();
        for (Account npc : npcs) {
            Tribe t = view.tribeOf(npc);
            if (t != null) npcsByTribe.computeIfAbsent(t.getId(), k -> new ArrayList<>()).add(npc);
        }
        Map<Long, List<Long>> playersByTribe = new HashMap<>();
        Map<Long, Tribe> tribeById = new HashMap<>();
        for (Village v : view.villages) {
            Account o = v.getOwner();
            Tribe t = o == null ? null : view.tribeOf(o);
            if (t == null || o.isNpc()) continue;
            tribeById.put(t.getId(), t);
            List<Long> list = playersByTribe.computeIfAbsent(t.getId(), k -> new ArrayList<>());
            if (!list.contains(o.getId())) list.add(o.getId());
        }
        for (var e : npcsByTribe.entrySet()) {
            Account duke = tribes.npcDuke(e.getKey());
            if (duke == null) continue;
            for (var p : playersByTribe.entrySet()) {
                if (p.getKey().equals(e.getKey())) continue;
                double sum = 0;
                for (Account npc : e.getValue()) {
                    double worst = 0;
                    for (Long player : p.getValue()) worst = Math.max(worst, scores.getOrDefault(npc.getId(), Map.of()).getOrDefault(player, 0.0));
                    sum += worst;
                }
                double avg = sum / e.getValue().size();
                TribeRelation.Kind k = view.relation(e.getKey(), p.getKey());
                try {
                    if (k == null && avg >= RAID) tribes.addRelation(duke, view.world, tribeById.get(p.getKey()).getTag(), "ENEMY");
                    else if (k == TribeRelation.Kind.ENEMY && avg < WATCH) tribes.endRelation(duke, view.world, p.getKey());
                } catch (TribeService.TribeException ignored) {
                    // (raced with another change of the relation)
                }
            }
        }
    }
}
