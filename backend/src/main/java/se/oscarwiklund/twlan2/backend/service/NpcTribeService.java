package se.oscarwiklund.twlan2.backend.service;

import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;
import se.oscarwiklund.twlan2.backend.service.npc.NpcRetirement;
import se.oscarwiklund.twlan2.backend.service.npc.NpcRhythm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

// NPC players in tribes: the sociable ones found tribes with generated names, recruit unaffiliated NPCs, set relations to
// other tribes (allies, non-aggression pacts, enemies) and now and then invite a real player. Everything goes through
// TribeService, so the NPCs obey the same rules as players. Driven by NpcService.tick once per NPC tick;
// switched off per world with the npcTribes setting.
@Service
public class NpcTribeService {

    private static final String[] FIRST = {"Iron", "Black", "Red", "Silver", "Golden", "Grey", "Northern", "Wild", "Free", "Stone", "Storm",
            "Crimson", "Ancient", "Shadow", "Bold", "Frost", "Ember", "Thunder", "Royal", "Hollow"};
    private static final String[] SECOND = {"Wolves", "Ravens", "Legion", "Order", "Company", "Clan", "Guard", "Riders", "Hawks", "Bears",
            "Wardens", "Brotherhood", "Lions", "Vanguard", "Pact", "Hand", "Foxes", "Crown", "Pilgrims", "Banner"};

    private final TribeService tribes;
    private final TribeRepository tribeRepository;
    private final TribeMemberRepository members;
    private final TribeInvitationRepository invitations;
    private final AccountRepository accounts;
    private final VillageRepository villages;
    private final WorldRepository worlds;
    private final NpcRhythm rhythm;
    private final Random rnd = new Random();

    public NpcTribeService(TribeService tribes, TribeRepository tribeRepository, TribeMemberRepository members,
                           TribeInvitationRepository invitations, AccountRepository accounts, VillageRepository villages,
                           WorldRepository worlds, NpcRhythm rhythm) {
        this.rhythm = rhythm;
        this.tribes = tribes;
        this.tribeRepository = tribeRepository;
        this.members = members;
        this.invitations = invitations;
        this.accounts = accounts;
        this.villages = villages;
        this.worlds = worlds;
    }

    // Stable per account (derived from the account id) and independent of the other personality traits.
    static double sociability(Account npc) { return sociability(npc.getId()); }

    static double sociability(long npcId) {
        return new Random(npcId * 15485863L + 11).nextDouble();
    }

    // A minority of NPCs (stable per account, independent of sociability) never join any tribe at all - not
    // everyone plays that way. The rest are governed by sociability as before (how eagerly, not whether).
    static boolean joinsTribes(Account npc) {
        return new Random(npc.getId() * 4290908717L + 23).nextDouble() < 0.65;
    }

    // World-days (at speed 1) before NPC-led tribes may turn hostile toward one another - early game stays
    // peaceful while everyone is still building up; real wars are a mid/late-game thing.
    private static final double WAR_ELIGIBLE_DAYS = 6;

    private static boolean warsAllowed(World world) {
        double speed = world.getSpeed() <= 0 ? 1 : world.getSpeed();
        double pace = Math.min(30, Math.max(1, Math.sqrt(speed))); // mirrors NpcRhythm.pace()
        return Duration.between(world.getCreatedAt(), Instant.now()).toMillis() >= WAR_ELIGIBLE_DAYS * 86_400_000L / pace;
    }

    private static double distance(Village a, Village b) {
        return Math.hypot(a.getX() - b.getX(), a.getY() - b.getY());
    }

    @Transactional
    public void tick() {
        for (World world : worlds.findAll()) {
            if (!WorldSettings.bool(world, "npcTribes")) continue;
            try {
                tick(world);
            } catch (TribeService.TribeException | IllegalArgumentException ignored) {
                // a rule refused what the NPC tried (full tribe, name taken, ...): it just tries something else next time
            }
        }
    }

    private void tick(World world) {
        // NPC accounts that live in this world, and each one's home village (first found) for proximity checks
        // (one query for the world instead of one per NPC: with hundreds of NPCs that alone took seconds per tick)
        Set<Long> livesHere = new HashSet<>();
        Map<Long, Village> homeVillageOf = new HashMap<>();
        for (Village v : villages.findByWorld(world)) {
            if (v.getOwner() == null) continue;
            livesHere.add(v.getOwner().getId());
            homeVillageOf.putIfAbsent(v.getOwner().getId(), v);
        }
        Instant now = Instant.now();
        List<Account> npcs = new ArrayList<>();
        Set<Long> npcIds = new HashSet<>(); // every NPC account, awake or not
        for (Account a : accounts.findByNpc(true)) {
            npcIds.add(a.getId());
            // (asleep: answers the invitation in the morning; retired: stopped playing for good, see NpcRetirement)
            if (livesHere.contains(a.getId()) && rhythm.isAwake(a.getId(), world) && !NpcRetirement.isRetired(a, world, now)) npcs.add(a);
        }
        if (npcs.size() < 2) return;
        Map<Long, Tribe> tribeOf = tribes.tribeByAccount(world);

        try {
            applications(world, npcs, npcIds, tribeOf, homeVillageOf);
        } catch (TribeService.TribeException | IllegalArgumentException ignored) {
            // refused by a rule: the rest of this tick still runs
        }
        answerInvitations(world, npcs, tribeOf);
        found(world, npcs, tribeOf);
        recruit(world, npcs, tribeOf, homeVillageOf);
        inviteRealPlayer(world, tribeOf);
        relations(world);
    }

    // Those without a tribe usually accept, the others turn them down.
    private void answerInvitations(World world, List<Account> npcs, Map<Long, Tribe> tribeOf) {
        Map<Long, List<TribeInvitation>> held = new HashMap<>();
        for (TribeInvitation i : invitations.findByWorldId(world.getId())) held.computeIfAbsent(i.getAccountId(), k -> new ArrayList<>()).add(i);
        for (Account npc : npcs) {
            List<TribeInvitation> mine = held.get(npc.getId());
            if (mine == null) continue;
            mine.sort(Comparator.comparing(TribeInvitation::getCreatedAt).reversed());
            for (TribeInvitation i : mine) {
                if (tribeOf.containsKey(npc.getId())) {
                    tribes.reject(npc, world, i.getId());
                } else if (!joinsTribes(npc)) {
                    if (rnd.nextDouble() < 0.3) tribes.reject(npc, world, i.getId()); // never joins, but clears out stale invitations eventually
                } else if (rnd.nextDouble() < 0.25 + 0.5 * sociability(npc)) {
                    try {
                        tribes.accept(npc, world, i.getId());
                        tribeOf.put(npc.getId(), tribeRepository.findById(i.getTribeId()).orElse(null));
                    } catch (TribeService.TribeException refused) {
                        // the tribe filled up (or is gone) since it invited: turn it down, so it can't stall the others
                        tribes.reject(npc, world, i.getId());
                    }
                } else if (rnd.nextDouble() < 0.2) {
                    tribes.reject(npc, world, i.getId());
                }
            }
        }
    }

    // Sociable NPCs without a tribe found one while the world has fewer than about one tribe per eight NPCs.
    private void found(World world, List<Account> npcs, Map<Long, Tribe> tribeOf) {
        int wanted = Math.max(1, npcs.size() / 8);
        if (rnd.nextDouble() > 0.3) return; // (cheap check first: counting the live tribes costs a query per tribe)
        Set<Long> tribesWithMembers = new HashSet<>();
        for (TribeMember m : members.findByWorldId(world.getId())) tribesWithMembers.add(m.getTribeId());
        long existing = tribeRepository.findByWorldId(world.getId()).stream().filter(t -> tribesWithMembers.contains(t.getId())).count();
        if (existing >= wanted) return;
        List<Account> candidates = new ArrayList<>();
        for (Account a : npcs) if (!tribeOf.containsKey(a.getId()) && joinsTribes(a) && sociability(a) > 0.45) candidates.add(a);
        if (candidates.isEmpty()) return;
        Account founder = candidates.get(rnd.nextInt(candidates.size()));
        for (int attempt = 0; attempt < 12; attempt++) {
            String first = FIRST[rnd.nextInt(FIRST.length)], second = SECOND[rnd.nextInt(SECOND.length)];
            String tag = "" + first.charAt(0) + second.charAt(0) + (attempt < 6 ? "" : String.valueOf(rnd.nextInt(90) + 10));
            try {
                Tribe t = tribes.found(founder, world, first + " " + second, tag);
                tribeOf.put(founder.getId(), t);
                return;
            } catch (TribeService.TribeException nameTaken) {
                // try another name
            }
        }
    }

    // NPC tribes below their target size invite unaffiliated NPCs, who answer on a later tick. Prefers
    // geographically close NPCs over the whole map so tribes end up clustered in a region, like real alliances.
    private void recruit(World world, List<Account> npcs, Map<Long, Tribe> tribeOf, Map<Long, Village> homeVillageOf) {
        Map<Long, List<TribeMember>> byTribe = new HashMap<>();
        for (TribeMember m : members.findByWorldId(world.getId())) byTribe.computeIfAbsent(m.getTribeId(), k -> new ArrayList<>()).add(m);
        Map<Long, Account> byId = new HashMap<>();
        for (Account a : npcs) byId.put(a.getId(), a);
        for (Map.Entry<Long, List<TribeMember>> e : byTribe.entrySet()) {
            TribeMember founder = e.getValue().stream().filter(TribeMember::isFounder).findFirst().orElse(null);
            Account leader = founder == null ? null : byId.get(founder.getAccountId());
            if (leader == null) continue; // only NPC-led tribes recruit on their own
            int target = Math.min(tribes.memberLimit(world), 3 + (int) (sociability(leader) * 9));
            if (e.getValue().size() >= target || rnd.nextDouble() > 0.15) continue;
            List<Account> free = new ArrayList<>();
            for (Account a : npcs) if (!tribeOf.containsKey(a.getId()) && joinsTribes(a)) free.add(a);
            if (free.isEmpty()) continue;
            Village near = homeVillageOf.get(leader.getId());
            Account pick;
            if (near == null) {
                pick = free.get(rnd.nextInt(free.size()));
            } else {
                free.sort(Comparator.comparingDouble(a -> {
                    Village v = homeVillageOf.get(a.getId());
                    return v == null ? Double.MAX_VALUE : distance(near, v);
                }));
                int pool = Math.min(free.size(), 6); // pick among the closest few, not always the single nearest
                pick = free.get(rnd.nextInt(pool));
            }
            try {
                tribes.invite(leader, world, pick.getUsername());
            } catch (TribeService.TribeException alreadyInvited) {
                // it holds an invitation from this tribe already
            }
        }
    }

    // ---- applications: the NPCs ask to join, and NPC leaders answer ----------------------------------------------

    private static final String[] APPLICATION_TEXTS = {
            "Greetings! I would like to join your tribe.",
            "Hello, I am looking for a tribe and yours caught my eye. May I join?",
            "I am active, build steadily and defend my allies. Please let me in.",
            "Request to join your tribe. I will pull my weight.",
            "Good day! Do you have room for another player?"};
    // An NPC's application that nobody answered in this long (real time) is taken back, so it can ask someone else.
    private static final long NPC_APPLICATION_TTL_MS = 12L * 3_600_000L;
    private static final int MAX_NPC_APPLICATIONS = 2;

    private Map<Long, List<TribeMember>> membersByTribe(World world) {
        Map<Long, List<TribeMember>> byTribe = new HashMap<>();
        for (TribeMember m : members.findByWorldId(world.getId())) byTribe.computeIfAbsent(m.getTribeId(), k -> new ArrayList<>()).add(m);
        return byTribe;
    }

    private static Long founderOf(List<TribeMember> ms) {
        if (ms == null) return null;
        for (TribeMember m : ms) if (m.isFounder()) return m.getAccountId();
        return null;
    }

    // How many members an NPC-led tribe wants (same rule as recruit()).
    private int targetSize(World world, long leaderId) {
        return Math.min(tribes.memberLimit(world), 3 + (int) (sociability(leaderId) * 9));
    }

    private void applications(World world, List<Account> npcs, Set<Long> npcIds, Map<Long, Tribe> tribeOf, Map<Long, Village> homeVillageOf) {
        Map<Long, List<TribeMember>> byTribe = membersByTribe(world);
        Map<Long, Account> awake = new HashMap<>();
        for (Account a : npcs) awake.put(a.getId(), a);
        answerApplications(world, awake, npcIds, byTribe, tribeOf);
        if (!WorldSettings.bool(world, "npcTribeApply")) return;
        openNpcTribes(world, awake, byTribe);
        applyToTribes(world, npcs, npcIds, tribeOf, homeVillageOf, byTribe);
    }

    // NPC-led tribes take applications (from players and from other NPCs); the NPC leader answers them.
    private void openNpcTribes(World world, Map<Long, Account> awake, Map<Long, List<TribeMember>> byTribe) {
        for (Tribe t : tribeRepository.findByWorldId(world.getId())) {
            if (t.isAllowApply()) continue;
            Long founder = founderOf(byTribe.get(t.getId()));
            Account leader = founder == null ? null : awake.get(founder);
            if (leader == null) continue; // led by a player (their own choice), or the NPC duke is asleep
            tribes.editRecruitment(leader, world, true, "Applications are welcome. The leader answers them when online.");
        }
    }

    // The NPC leader of a tribe answers the applications to it, in its own time: NPC applicants are taken in up to the
    // tribe's target size, players up to the member limit. A leader who has retired turns everyone down.
    private void answerApplications(World world, Map<Long, Account> awake, Set<Long> npcIds, Map<Long, List<TribeMember>> byTribe, Map<Long, Tribe> tribeOf) {
        Map<Long, List<TribeApplication>> pending = new HashMap<>();
        for (TribeApplication a : tribes.applicationsIn(world)) pending.computeIfAbsent(a.getTribeId(), k -> new ArrayList<>()).add(a);
        if (pending.isEmpty()) return;
        int limit = tribes.memberLimit(world);
        Instant now = Instant.now();
        for (Map.Entry<Long, List<TribeApplication>> e : pending.entrySet()) {
            List<TribeMember> ms = byTribe.getOrDefault(e.getKey(), List.of());
            Long founderId = founderOf(ms);
            if (founderId == null || !npcIds.contains(founderId)) continue; // a player leads it and answers for themselves
            Account leader = awake.get(founderId);
            boolean retired = false;
            if (leader == null) {
                leader = accounts.findById(founderId).orElse(null);
                if (leader == null || !NpcRetirement.isRetired(leader, world, now)) continue; // asleep: answers in the morning
                retired = true;
            }
            int size = ms.size();
            int target = targetSize(world, founderId);
            List<TribeApplication> list = new ArrayList<>(e.getValue());
            list.sort(Comparator.comparing(TribeApplication::getCreatedAt));
            for (TribeApplication a : list) {
                if (!retired && rnd.nextDouble() > 0.3) continue; // takes its time
                boolean room = size < (npcIds.contains(a.getAccountId()) ? target : limit);
                try {
                    if (retired || !room) {
                        tribes.rejectApplication(leader, world, a.getId());
                    } else {
                        tribes.acceptApplication(leader, world, a.getId());
                        size++;
                        tribeRepository.findById(e.getKey()).ifPresent(t -> tribeOf.put(a.getAccountId(), t));
                    }
                } catch (TribeService.TribeException refused) {
                    // already in a tribe by now, or the tribe filled up: nothing more to do
                }
            }
        }
    }

    // Unaffiliated NPCs now and then apply to a tribe that has room and takes applications. Prefers tribes near them, and
    // among those the ones with the most free seats; never sends more applications to a tribe than it has seats for.
    private void applyToTribes(World world, List<Account> npcs, Set<Long> npcIds, Map<Long, Tribe> tribeOf, Map<Long, Village> homeVillageOf,
                               Map<Long, List<TribeMember>> byTribe) {
        int limit = tribes.memberLimit(world);
        long now = Instant.now().toEpochMilli();
        Map<Long, Integer> pendingTo = new HashMap<>();
        Map<Long, Integer> pendingBy = new HashMap<>();
        Set<String> asked = new HashSet<>();
        for (TribeApplication a : tribes.applicationsIn(world)) {
            if (npcIds.contains(a.getAccountId()) && now - a.getCreatedAt().toEpochMilli() > NPC_APPLICATION_TTL_MS) {
                accounts.findById(a.getAccountId()).ifPresent(npc -> tribes.withdrawApplication(npc, world, a.getTribeId()));
                continue;
            }
            pendingTo.merge(a.getTribeId(), 1, Integer::sum);
            pendingBy.merge(a.getAccountId(), 1, Integer::sum);
            asked.add(a.getTribeId() + ":" + a.getAccountId());
        }
        List<Tribe> open = new ArrayList<>();
        Map<Long, Integer> room = new HashMap<>();
        Map<Long, Long> leaderOf = new HashMap<>();
        for (Tribe t : tribeRepository.findByWorldId(world.getId())) {
            if (!t.isAllowApply()) continue;
            List<TribeMember> ms = byTribe.getOrDefault(t.getId(), List.of());
            Long founder = founderOf(ms);
            if (founder == null) continue;
            int cap = npcIds.contains(founder) ? targetSize(world, founder) : limit;
            int free = cap - ms.size() - pendingTo.getOrDefault(t.getId(), 0);
            if (free <= 0) continue;
            open.add(t);
            room.put(t.getId(), free);
            leaderOf.put(t.getId(), founder);
        }
        Map<Long, TribeService.Standing> standings = null; // looked up when first needed
        Map<Long, Integer> required = new HashMap<>();
        for (Account npc : npcs) {
            if (open.isEmpty()) return;
            if (tribeOf.containsKey(npc.getId()) || !joinsTribes(npc)) continue;
            if (pendingBy.getOrDefault(npc.getId(), 0) >= MAX_NPC_APPLICATIONS) continue;
            if (rnd.nextDouble() > 0.004 + 0.012 * sociability(npc)) continue; // (per tick, every few seconds)
            if (standings == null) {
                standings = tribes.standings(world);
                for (Tribe t : open) required.put(t.getId(), tribes.requiredPoints(world, t.getId(), standings));
            }
            int mine = standings.getOrDefault(npc.getId(), new TribeService.Standing(0, 0, 0)).points();
            List<Tribe> pool = new ArrayList<>();
            for (Tribe t : open) {
                // (only tribes whose point requirement the NPC meets, and not ones it has asked already)
                if (!asked.contains(t.getId() + ":" + npc.getId()) && required.getOrDefault(t.getId(), 0) <= mine) pool.add(t);
            }
            if (pool.isEmpty()) continue;
            Village here = homeVillageOf.get(npc.getId());
            if (here == null) {
                Collections.shuffle(pool, rnd);
            } else {
                pool.sort(Comparator.comparingDouble(t -> {
                    Village v = homeVillageOf.get(leaderOf.get(t.getId()));
                    return v == null ? Double.MAX_VALUE : distance(here, v);
                }));
            }
            List<Tribe> near = pool.subList(0, Math.min(pool.size(), 5));
            int total = 0;
            for (Tribe t : near) total += room.get(t.getId());
            int roll = rnd.nextInt(total);
            Tribe pick = near.get(near.size() - 1);
            for (Tribe t : near) {
                roll -= room.get(t.getId());
                if (roll < 0) { pick = t; break; }
            }
            try {
                tribes.apply(npc, world, pick.getId(), APPLICATION_TEXTS[rnd.nextInt(APPLICATION_TEXTS.length)]);
            } catch (TribeService.TribeException refused) {
                continue; // (it holds an invitation from that tribe already, say)
            }
            pendingBy.merge(npc.getId(), 1, Integer::sum);
            asked.add(pick.getId() + ":" + npc.getId());
            if (room.merge(pick.getId(), -1, Integer::sum) <= 0) open.remove(pick);
        }
    }

    // From time to time a well-grown NPC tribe invites a real player who has no tribe.
    private void inviteRealPlayer(World world, Map<Long, Tribe> tribeOf) {
        if (rnd.nextDouble() > 0.006) return;
        List<Account> players = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Village v : villages.findByWorld(world)) {
            Account o = v.getOwner();
            if (o != null && !o.isNpc() && v.getOwnerType() == OwnerType.PLAYER && seen.add(o.getId()) && !tribeOf.containsKey(o.getId())
                    && invitations.findByWorldIdAndAccountIdOrderByCreatedAtDesc(world.getId(), o.getId()).size() < 2) players.add(o);
        }
        if (players.isEmpty()) return;
        Account player = players.get(rnd.nextInt(players.size()));
        List<Tribe> options = new ArrayList<>();
        for (Tribe t : tribeRepository.findByWorldId(world.getId())) {
            List<TribeMember> ms = members.findByTribeId(t.getId());
            boolean npcLed = ms.stream().anyMatch(m -> m.isFounder() && accounts.findById(m.getAccountId()).map(Account::isNpc).orElse(false));
            if (npcLed && ms.size() >= 3 && ms.size() < tribes.memberLimit(world)
                    && invitations.findByTribeIdAndAccountId(t.getId(), player.getId()).isEmpty()) options.add(t);
        }
        if (options.isEmpty()) return;
        Tribe from = options.get(rnd.nextInt(options.size()));
        TribeMember founder = members.findByTribeId(from.getId()).stream().filter(TribeMember::isFounder).findFirst().orElse(null);
        if (founder == null) return;
        Account leader = accounts.findById(founder.getAccountId()).orElse(null);
        if (leader != null) tribes.invite(leader, world, player.getUsername());
    }

    // NPC-led tribes now and then set (or end) a relation to another tribe. Non-binding, but NPC attacks follow it.
    private void relations(World world) {
        List<Tribe> all = tribeRepository.findByWorldId(world.getId());
        if (all.size() < 2 || rnd.nextDouble() > 0.05) return;
        Tribe a = all.get(rnd.nextInt(all.size()));
        Tribe b = all.get(rnd.nextInt(all.size()));
        if (a.getId().equals(b.getId())) return;
        TribeMember founder = members.findByTribeId(a.getId()).stream().filter(TribeMember::isFounder).findFirst().orElse(null);
        Account leader = founder == null ? null : accounts.findById(founder.getAccountId()).orElse(null);
        if (leader == null || !leader.isNpc()) return;
        TribeRelation.Kind current = tribes.relationOf(a.getId(), b.getId());
        // toward players' tribes an Enemy mark follows the NPCs' hostility (NpcHostilityService), never chance
        boolean players = members.findByTribeId(b.getId()).stream().anyMatch(m -> accounts.findById(m.getAccountId()).map(x -> !x.isNpc()).orElse(false));
        if (current != null) {
            if (rnd.nextDouble() < 0.1 && !(players && current == TribeRelation.Kind.ENEMY)) tribes.endRelation(leader, world, b.getId());
            return;
        }
        boolean warsOk = warsAllowed(world) && !players;
        double roll = rnd.nextDouble();
        String kind = warsOk ? (roll < 0.4 ? "NAP" : roll < 0.7 ? "PARTNER" : "ENEMY") : (roll < 0.57 ? "NAP" : "PARTNER"); // early game stays peaceful
        tribes.addRelation(leader, world, b.getTag(), kind);
    }
}
