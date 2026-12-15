package se.oscarwiklund.twlan2.backend.service.npc;

import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.NpcHostilityRepository;
import se.oscarwiklund.twlan2.backend.repo.NpcIntelRepository;
import se.oscarwiklund.twlan2.backend.repo.VillageRepository;
import se.oscarwiklund.twlan2.backend.service.WorldSettings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

// What NPCs know: intel about villages they scouted or fought at (table `npc_intel`; whom they are hostile to is
// NpcHostilityService, cleaned up here too). An NPC only learns what a player could: what its scouts report, what
// its battles show. The rest is guessed from public information (points).
@Service
public class NpcIntelService {

    // A picture of a garrison is trusted for this many *world* seconds (real time divided by the world speed).
    public static final double FRESH_WORLD_SECONDS = 5400;
    // a war target too strong for the NPC is not scouted again for this many world hours, or until its army is this much stronger
    public static final double SAVING_WORLD_HOURS = 24;
    public static final double SAVING_GROWTH = 1.25;

    private final NpcIntelRepository intel;
    private final NpcHostilityRepository hostility;
    private final VillageRepository villages;

    public NpcIntelService(NpcIntelRepository intel, NpcHostilityRepository hostility, VillageRepository villages) {
        this.intel = intel;
        this.hostility = hostility;
        this.villages = villages;
    }

    // ---- pure helpers ----------------------------------------------------------------------------------------------

    public static String format(Map<UnitType, Integer> troops) {
        StringBuilder sb = new StringBuilder();
        for (var e : new TreeMap<>(troops).entrySet()) {
            if (e.getValue() == null || e.getValue() <= 0) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey().name()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    public static Map<UnitType, Integer> parse(String troops) {
        Map<UnitType, Integer> out = new EnumMap<>(UnitType.class);
        if (troops == null || troops.isBlank()) return out;
        for (String part : troops.split(",")) {
            String[] kv = part.split(":");
            try {
                out.put(UnitType.valueOf(kv[0]), Integer.parseInt(kv[1]));
            } catch (RuntimeException ignored) {
                // a value we do not know: skip it
            }
        }
        return out;
    }

    // True while the garrison picture is recent enough to attack on. The speed multiplier is capped at 50 (like
    // NpcHostilityService.decayed) - without the cap, a world running at several hundred/thousand x speed turns the 90
    // "world minutes" into single-digit REAL seconds, shorter than the NPC tick interval itself: intel goes stale
    // before an NPC ever gets a chance to act on it, so it only ever re-scouts and never actually attacks (observed
    // live: near-zero battles logged on x500/x1000 worlds despite heavy, healthy scouting activity).
    public static boolean fresh(NpcIntel i, double worldSpeed, Instant now) {
        if (i == null || i.getSeenAt() == null || i.getTroops() == null) return false;
        double worldSeconds = Duration.between(i.getSeenAt(), now).toMillis() / 1000.0 * Math.min(50, Math.max(1, worldSpeed));
        return worldSeconds <= FRESH_WORLD_SECONDS;
    }

    // Saving up for a war target that was too strong (#123): its old report stands in for fresh scouting until the army
    // has grown by SAVING_GROWTH or SAVING_WORLD_HOURS have passed (world hours, speed capped at 50 like fresh()).
    public static boolean saving(NpcIntel i, double armyPower, double worldSpeed, Instant now) {
        if (i == null || i.getSavingPower() == null || i.getSavingSince() == null || i.getTroops() == null) return false;
        double hours = Duration.between(i.getSavingSince(), now).toMillis() / 3_600_000.0 * Math.min(50, Math.max(1, worldSpeed));
        return hours < SAVING_WORLD_HOURS && armyPower < SAVING_GROWTH * i.getSavingPower();
    }

    // ---- intel -----------------------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Map<Long, NpcIntel> of(Long accountId) {
        Map<Long, NpcIntel> map = new HashMap<>();
        for (NpcIntel i : intel.findByAccountId(accountId)) map.put(i.getTargetVillageId(), i);
        return map;
    }

    private NpcIntel row(World world, Account npc, Village target) {
        return intel.findByAccountIdAndTargetVillageId(npc.getId(), target.getId()).orElseGet(() -> {
            NpcIntel i = new NpcIntel();
            i.setWorldId(world.getId());
            i.setAccountId(npc.getId());
            i.setTargetVillageId(target.getId());
            return i;
        });
    }

    // Scouts made it through: resources (spy level 1), buildings (2: the wall) and the garrison at home (3).
    @Transactional
    public void spy(World world, Account npc, Village target, int level, Map<UnitType, Integer> homeTroops, Integer wall,
                    double wood, double clay, double iron, int scoutsSent) {
        NpcIntel i = row(world, npc, target);
        i.setSource("SCOUT");
        i.setSeenAt(Instant.now());
        if (level >= 1) { i.setWood((int) wood); i.setClay((int) clay); i.setIron((int) iron); }
        if (level >= 2 && wall != null) i.setWall(wall);
        if (level >= 3) {
            i.setTroops(format(homeTroops));
            i.setSavingPower(null); // a new picture: judged afresh
            i.setSavingSince(null);
        }
        else if (i.getTroops() != null) i.setTroops(null); // no garrison seen: not enough to attack on
        scoutRun(world, npc, target, i, level >= 3, scoutsSent);
        intel.save(i);
    }

    // Every scout died (or too few came through to see anything): a failed run.
    @Transactional
    public void scoutsLost(World world, Account npc, Village target, int scoutsSent) {
        NpcIntel i = row(world, npc, target);
        scoutRun(world, npc, target, i, false, scoutsSent);
        intel.save(i);
    }

    // Counts scouting runs that saw no garrison in a row. They count per player: scouts that die at one of a player's
    // villages die at the others too, and counted per village a player with 10 villages saw 20 dead parties before the
    // pause. Two failed runs at any of the player's villages pause scouting all of them for the world's
    // warScoutPauseHours (NpcMilitary honours the pause for war targets). A run that saw the garrison resets its village.
    private void scoutRun(World world, Account npc, Village target, NpcIntel i, boolean sawGarrison, int scoutsSent) {
        i.setScoutsSent(scoutsSent);
        if (sawGarrison) {
            i.setFailedScouts(0);
            i.setScoutPausedUntil(null);
            return;
        }
        i.setFailedScouts(i.getFailedScouts() + 1);
        Instant now = Instant.now();
        List<Village> theirs = villagesOfOwner(world, target);
        Set<Long> ids = new HashSet<>();
        for (Village v : theirs) ids.add(v.getId());
        int failed = i.getFailedScouts();
        for (NpcIntel other : intel.findByAccountId(npc.getId())) {
            if (ids.contains(other.getTargetVillageId()) && !other.getTargetVillageId().equals(target.getId())) failed += other.getFailedScouts();
        }
        if (failed < 2) return;
        double hours = Math.max(0, WorldSettings.number(world, "warScoutPauseHours"));
        Instant until = now.plusMillis(Math.round(hours * 3_600_000));
        for (Village v : theirs) {
            NpcIntel r = v.getId().equals(target.getId()) ? i : row(world, npc, v);
            if (r.getScoutPausedUntil() != null && r.getScoutPausedUntil().isAfter(now)) continue; // already paused
            r.setScoutPausedUntil(until);
            if (r != i) intel.save(r);
        }
    }

    private List<Village> villagesOfOwner(World world, Village target) {
        if (target.getOwner() == null) return List.of(target);
        return villages.findByOwner(target.getOwner()).stream()
                .filter(v -> v.getWorld() != null && world.getId().equals(v.getWorld().getId())).toList();
    }

    // A scouted war target is too strong to attack: remember the army's power the first time, see saving().
    @Transactional
    public void tooStrong(Long accountId, Long targetVillageId, double armyPower) {
        intel.findByAccountIdAndTargetVillageId(accountId, targetVillageId).ifPresent(i -> {
            if (i.getSavingPower() != null) return;
            i.setSavingPower(armyPower);
            i.setSavingSince(Instant.now());
            intel.save(i);
        });
    }

    // The scouting pause is over: start counting failed runs afresh at every village of that player (the count is per player).
    @Transactional
    public void resumeScouting(World world, Long accountId, Village target) {
        Set<Long> ids = new HashSet<>();
        for (Village v : villagesOfOwner(world, target)) ids.add(v.getId());
        for (NpcIntel i : intel.findByAccountId(accountId)) {
            if (!ids.contains(i.getTargetVillageId())) continue;
            i.setFailedScouts(0);
            i.setScoutPausedUntil(null);
            intel.save(i);
        }
    }

    // A battle at the target: after a win its garrison is gone; after a loss the NPC knows less than before.
    @Transactional
    public void battle(World world, Account npc, Village target, boolean won, int wallAfter, int loot) {
        NpcIntel i = row(world, npc, target);
        Instant now = Instant.now();
        i.setLastAttackAt(now);
        i.setRaids(i.getRaids() + 1);
        i.setSavingPower(null); // it attacked: no longer saving up
        i.setSavingSince(null);
        if (won) {
            i.setSource("BATTLE");
            i.setSeenAt(now);
            i.setTroops("");
            i.setWall(wallAfter);
            i.setLastResult("WON");
            i.setLossStreak(0);
            i.setLastLoot(loot);
            // the resources it saw are stale now (it took some): forget them, a raid estimate uses the loot
            i.setWood(null); i.setClay(null); i.setIron(null);
        } else {
            i.setLastResult("LOST");
            i.setLosses(i.getLosses() + 1);
            i.setLossStreak(i.getLossStreak() + 1);
            i.setTroops(null); // the old picture was wrong
        }
        intel.save(i);
    }

    @Transactional
    public void dropVillage(Long villageId) { intel.deleteByTargetVillageId(villageId); }

    // ---- cleanup ---------------------------------------------------------------------------------------------------

    @Transactional
    public void deleteAccountData(Long accountId) {
        intel.deleteByAccountId(accountId);
        hostility.deleteByAccountId(accountId);
        hostility.deleteByEnemyAccountId(accountId);
    }

    @Transactional
    public void deleteWorldData(Long worldId) {
        intel.deleteByWorldId(worldId);
        hostility.deleteByWorldId(worldId);
    }
}
