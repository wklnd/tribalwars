package se.oscarwiklund.twlan2.backend.service;

import se.oscarwiklund.twlan2.backend.live.LiveUpdates;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

// Tracks the achievements of AchievementCatalog: game events bump counters, dynamic values (points, ranks,
// years played) are refreshed every half minute, and every level reached is recorded once as an AchievementUnlock.
// Real players always earn achievements; whether NPCs do too is the "npcAchievements" world setting
// (off/levels/full - see WorldSettings): off is the classic default, levels lets them unlock/show up on the
// achievement ranking without ever winning a daily "of the day" award, full lets them win those too.
@Service
public class AchievementService {

    private final LiveUpdates live;
    private final WorldPoints worldPoints;
    private final AchievementCounterRepository counters;
    private final AchievementUnlockRepository unlocks;
    private final DailyStatRepository dailyStats;
    private final AccountRepository accounts;
    private final WorldRepository worlds;
    private final VillageRepository villages;
    private final BuildingRepository buildings;
    private final TribeMemberRepository tribeMembers;

    private final GameLock gameLock;

    private final FriendshipRepository friendships;

    public AchievementService(LiveUpdates live, WorldPoints worldPoints, AchievementCounterRepository counters, AchievementUnlockRepository unlocks,
                              DailyStatRepository dailyStats, AccountRepository accounts, WorldRepository worlds,
                              VillageRepository villages, BuildingRepository buildings, TribeMemberRepository tribeMembers, GameLock gameLock,
                              FriendshipRepository friendships) {
        this.gameLock = gameLock;
        this.friendships = friendships;
        this.live = live;
        this.worldPoints = worldPoints;
        this.counters = counters;
        this.unlocks = unlocks;
        this.dailyStats = dailyStats;
        this.accounts = accounts;
        this.worlds = worlds;
        this.villages = villages;
        this.buildings = buildings;
        this.tribeMembers = tribeMembers;
    }

    // ---- recording -----------------------------------------------------------------------------------------

    private static boolean earns(Account a, World world) {
        if (a == null) return false;
        return !a.isNpc() || npcsEarn(world);
    }

    private static boolean npcsEarn(World world) {
        return !"off".equals(WorldSettings.get(world, "npcAchievements"));
    }

    private static boolean npcsCompeteDaily(World world) {
        return "full".equals(WorldSettings.get(world, "npcAchievements"));
    }

    @Transactional
    public void count(Account account, World world, String key, long amount) {
        if (!earns(account, world) || world == null || amount == 0) return;
        bump(account, world, key, amount);
        evaluate(account, world);
    }

    private void bump(Account account, World world, String key, long amount) {
        AchievementCounter c = counters.findByAccountIdAndWorldIdAndCounterKey(account.getId(), world.getId(), key).orElseGet(() -> {
            AchievementCounter n = new AchievementCounter();
            n.setAccountId(account.getId());
            n.setWorldId(world.getId());
            n.setCounterKey(key);
            return n;
        });
        c.setValue(c.getValue() + amount);
        counters.save(c);
    }

    private void set(Account account, World world, String key, long value) {
        AchievementCounter c = counters.findByAccountIdAndWorldIdAndCounterKey(account.getId(), world.getId(), key).orElseGet(() -> {
            AchievementCounter n = new AchievementCounter();
            n.setAccountId(account.getId());
            n.setWorldId(world.getId());
            n.setCounterKey(key);
            return n;
        });
        c.setValue(value);
        counters.save(c);
    }

    // Like set(), but only replaces the value when the new one is bigger (peak-of-a-single-event achievements).
    private void setMax(Account account, World world, String key, long value) {
        AchievementCounter c = counters.findByAccountIdAndWorldIdAndCounterKey(account.getId(), world.getId(), key).orElseGet(() -> {
            AchievementCounter n = new AchievementCounter();
            n.setAccountId(account.getId());
            n.setWorldId(world.getId());
            n.setCounterKey(key);
            return n;
        });
        if (value > c.getValue()) {
            c.setValue(value);
            counters.save(c);
        }
    }

    // defenderOwner is null for barbarian villages; the losses are unit totals.
    @Transactional
    public void onBattle(Account attacker, Account defenderOwner, World world, boolean attackerWon, long defenderUnitsBefore,
                         long defenderLosses, long loot, long noblesKilled) {
        if (attacker == null || world == null) return;
        boolean self = defenderOwner != null && defenderOwner.getId().equals(attacker.getId());
        // opponents defeated (ranking, profile) count for everyone, NPCs too; only the achievements are gated
        if (defenderLosses > 0 && !self) {
            bump(attacker, world, "kills", defenderLosses);
            bump(attacker, world, "kills_att", defenderLosses);
        }
        if (self || !earns(attacker, world)) return; // fighting yourself earns nothing
        if (defenderOwner != null && !self) {
            markOnce(attacker, world, "target:" + defenderOwner.getId());
        }
        if (noblesKilled > 0) bump(attacker, world, "nobles_killed", noblesKilled);
        if (attackerWon && defenderUnitsBefore > 0) bump(attacker, world, "armies", 1);
        if (loot > 0) {
            bump(attacker, world, "loot", loot);
            bump(attacker, world, "plunders", 1);
        }
        DailyStat day = today(world, attacker);
        day.setKills(day.getKills() + defenderLosses);
        day.setLoot(day.getLoot() + loot);
        if (loot > 0) day.setPlunders(day.getPlunders() + 1);
        dailyStats.save(day);
        evaluate(attacker, world);
    }

    // loyaltyAfter is where the loyalty ended (<= 0 = conquered).
    @Transactional
    public void onNobles(Account attacker, World world, double loyaltyAfter, boolean conquered) {
        if (!earns(attacker, world) || world == null) return;
        if (conquered && loyaltyAfter == 0) bump(attacker, world, "lucky", 1); // brought down to exactly 0
        if (!conquered && loyaltyAfter > 0 && loyaltyAfter <= 1) bump(attacker, world, "unlucky", 1);
    }

    @Transactional
    public void onConquest(Account attacker, World world) {
        if (!earns(attacker, world) || world == null) return;
        bump(attacker, world, "conquests", 1);
        DailyStat day = today(world, attacker);
        day.setConquests(day.getConquests() + 1);
        dailyStats.save(day);
        evaluate(attacker, world);
    }

    // A real player's village was conquered while under someone else's attack, and their beginner protection
    // had expired within the last week ("victim").
    @Transactional
    public void onConquered(Account previousOwner, World world) {
        if (!earns(previousOwner, world) || world == null || previousOwner.getCreatedAt() == null) return;
        double protectionMinutes = WorldSettings.number(world, "beginnerProtection");
        Instant protectionEnd = previousOwner.getCreatedAt().plusSeconds((long) (protectionMinutes * 60));
        Instant now = Instant.now();
        if (!now.isBefore(protectionEnd) && now.isBefore(protectionEnd.plus(7, ChronoUnit.DAYS))) {
            count(previousOwner, world, "conquered_after_protection", 1);
        }
    }

    // Units the attacker lost that were destroyed while defending this village ("defender_of_day"/"protector").
    @Transactional
    public void onDefend(Account defender, Account attacker, World world, long attackerLosses) {
        if (defender == null || world == null || attackerLosses <= 0) return;
        if (attacker != null && attacker.getId().equals(defender.getId())) return; // fighting yourself defeats no opponent
        bump(defender, world, "kills", attackerLosses); // the attackers it killed count as opponents defeated
        bump(defender, world, "kills_def", attackerLosses);
        if (!earns(defender, world)) return;
        DailyStat day = today(world, defender);
        day.setDefended(day.getDefended() + attackerLosses);
        dailyStats.save(day);
        evaluate(defender, world);
    }

    // Same, credited to a tribe-mate whose stationed troops helped fight off the attack ("supporter_of_day"/"stalwart").
    @Transactional
    public void onSupport(Account supporter, World world, long attackerLosses) {
        if (supporter == null || world == null || attackerLosses <= 0) return;
        bump(supporter, world, "kills", attackerLosses);
        bump(supporter, world, "kills_sup", attackerLosses);
        if (!earns(supporter, world)) return;
        DailyStat day = today(world, supporter);
        day.setSupported(day.getSupported() + attackerLosses);
        dailyStats.save(day);
    }

    // The biggest single-battle loss count from attacking your own village ("self_attack" tracks a peak, not a sum).
    @Transactional
    public void onSelfAttackLoss(Account attacker, World world, long lostThisBattle) {
        if (!earns(attacker, world) || world == null || lostThisBattle <= 0) return;
        setMax(attacker, world, "self_attack_max", lostThisBattle);
        evaluate(attacker, world);
    }

    private void markOnce(Account account, World world, String key) {
        if (counters.findByAccountIdAndWorldIdAndCounterKey(account.getId(), world.getId(), key).isEmpty()) {
            bump(account, world, key, 1);
        }
    }

    private DailyStat today(World world, Account account) {
        long day = LocalDate.now().toEpochDay();
        return dailyStats.findByWorldIdAndEpochDayAndAccountId(world.getId(), day, account.getId()).orElseGet(() -> {
            DailyStat s = new DailyStat();
            s.setWorldId(world.getId());
            s.setEpochDay(day);
            s.setAccountId(account.getId());
            return s;
        });
    }

    // ---- evaluation ----------------------------------------------------------------------------------------

    private Map<String, Long> values(Account account, World world) {
        Map<String, Long> v = new HashMap<>();
        for (AchievementCounter c : counters.findByAccountIdAndWorldId(account.getId(), world.getId())) v.put(c.getCounterKey(), c.getValue());
        v.put("targets", counters.countByAccountIdAndWorldIdAndCounterKeyStartingWith(account.getId(), world.getId(), "target:"));
        long years = account.getCreatedAt() == null ? 0 : ChronoUnit.YEARS.between(
                account.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate(), LocalDate.now());
        v.put("years", Math.max(0, years));
        // consecutive days in the current tribe: naturally resets on every join (leaving/switching starts a new row)
        long tribeDays = tribeMembers.findByWorldIdAndAccountId(world.getId(), account.getId())
                .map(m -> Math.max(0, ChronoUnit.DAYS.between(m.getJoinedAt(), Instant.now())))
                .orElse(0L);
        v.put("tribe_days", tribeDays);
        v.put("friends", friendships.countFriends(account.getId()));
        return v;
    }

    // For rank-like values (lowerIsBetter) a smaller number is better.
    static int levelFor(AchievementCatalog.Def d, Long value) {
        if (value == null) return 0;
        int level = 0;
        for (int i = 0; i < d.thresholds().length; i++) {
            boolean reached = d.lowerIsBetter() ? value > 0 && value <= d.thresholds()[i] : value >= d.thresholds()[i];
            if (reached) level = i + 1;
        }
        // two "of the day" repeats count days won: the plain ones need 1, the repeat ones 2
        return level;
    }

    // Backfills every level up to the one now reached, not just the top one.
    @Transactional
    public void evaluate(Account account, World world) {
        if (!earns(account, world) || world == null) return;
        Map<String, Long> v = values(account, world);
        Set<String> have = new HashSet<>();
        for (AchievementUnlock u : unlocks.findByAccountIdAndWorldId(account.getId(), world.getId())) have.add(u.getAchievementKey() + "#" + u.getUnlockLevel());
        for (AchievementCatalog.Def d : AchievementCatalog.all()) {
            long value = valueOf(d, v);
            if (!d.tracked()) continue;
            int level = levelFor(d, value);
            for (int l = 1; l <= level; l++) {
                if (have.add(d.key() + "#" + l)) {
                    AchievementUnlock u = new AchievementUnlock();
                    u.setAccountId(account.getId());
                    u.setWorldId(world.getId());
                    u.setAchievementKey(d.key());
                    u.setUnlockLevel(l);
                    unlocks.save(u);
                    live.toAccount(account, world.getId(), LiveUpdates.ACHIEVEMENTS);
                }
            }
        }
    }

    private static final Set<String> DAILY_REPEATS = Set.of("vanquisher", "affluent", "protector", "stalwart");

    // The plain "of the day" achievement and its "repeat" counterpart share the same counter.
    static long valueOf(AchievementCatalog.Def d, Map<String, Long> v) {
        if (d.metric() == null) return 0;
        long value = v.getOrDefault(d.metric(), 0L);
        return DAILY_REPEATS.contains(d.key()) ? (value >= 2 ? 1 : 0) : value;
    }

    // ---- periodic: points, ranks, daily winners --------------------------------------------------------------

    @Scheduled(fixedDelayString = "${game.achievement-refresh-ms:30000}", initialDelay = 15000)
    @Transactional
    public void refresh() {
        gameLock.holdForTransaction(); // until this sweep has committed
        for (World world : worlds.findAll()) {
            refreshRanks(world);
            awardDailyWinners(world);
        }
    }

    private void refreshRanks(World world) {
        Map<Long, Integer> points = new HashMap<>();
        Map<Long, Account> owners = new HashMap<>();
        Map<Long, Map<Integer, Integer>> continentPoints = new HashMap<>(); // account -> continent -> points
        Map<Long, Integer> villagePoints = worldPoints.byVillage(world);
        for (Village v : villages.findByWorld(world)) {
            if (v.getOwner() == null || v.getOwnerType() != OwnerType.PLAYER) continue;
            int p = villagePoints.getOrDefault(v.getId(), 0);
            points.merge(v.getOwner().getId(), p, Integer::sum);
            owners.put(v.getOwner().getId(), v.getOwner());
            int continent = (v.getY() / 100) * 10 + v.getX() / 100;
            continentPoints.computeIfAbsent(v.getOwner().getId(), k -> new HashMap<>()).merge(continent, p, Integer::sum);
        }
        for (Account a : owners.values()) {
            if (!earns(a, world)) continue;
            int mine = points.get(a.getId());
            long rank = 1 + points.values().stream().filter(p -> p > mine).count();
            // continent rank: among players with villages on the continent where the account has the most points
            var byContinent = continentPoints.get(a.getId());
            int continent = byContinent.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
            int continentMine = byContinent.get(continent);
            long continentRank = 1 + continentPoints.values().stream()
                    .filter(m -> m.getOrDefault(continent, 0) > continentMine).count();
            set(a, world, "points", mine);
            set(a, world, "rank_world", rank);
            set(a, world, "rank_continent", continentRank);
            evaluate(a, world);
        }
    }

    // Gives yesterday's (and any earlier unprocessed day's) "of the day" achievements; nothing is awarded retroactively past that.
    private void awardDailyWinners(World world) {
        long today = LocalDate.now().toEpochDay();
        Optional<AchievementCounter> marker = counters.findByAccountIdAndWorldIdAndCounterKey(0L, world.getId(), "daily_processed");
        long done = marker.map(AchievementCounter::getValue).orElse(today - 1); // nothing is awarded retroactively
        for (long day = done + 1; day < today; day++) {
            List<DailyStat> stats = dailyStats.findByWorldIdAndEpochDay(world.getId(), day);
            award(world, stats, DailyStat::getKills, "won_attacker_day");
            award(world, stats, DailyStat::getLoot, "won_looter_day");
            award(world, stats, DailyStat::getPlunders, "won_plunderer_day");
            award(world, stats, DailyStat::getConquests, "won_conquer_day");
            award(world, stats, DailyStat::getDefended, "won_defender_day");
            award(world, stats, DailyStat::getSupported, "won_supporter_day");
        }
        AchievementCounter c = marker.orElseGet(() -> {
            AchievementCounter n = new AchievementCounter();
            n.setAccountId(0L);
            n.setWorldId(world.getId());
            n.setCounterKey("daily_processed");
            return n;
        });
        c.setValue(today - 1);
        counters.save(c);
    }

    private void award(World world, List<DailyStat> stats, java.util.function.ToLongFunction<DailyStat> stat, String counter) {
        boolean full = npcsCompeteDaily(world);
        stats.stream().filter(s -> stat.applyAsLong(s) > 0)
                .filter(s -> full || accounts.findById(s.getAccountId()).map(a -> !a.isNpc()).orElse(true))
                .max(Comparator.comparingLong(stat)).ifPresent(best ->
                accounts.findById(best.getAccountId()).ifPresent(a -> count(a, world, counter, 1)));
    }

    // ---- admin: set an achievement's level --------------------------------------------------------------------

    // Metrics the game recomputes on its own (refresh(), values()): a level set by hand would not stick.
    static final Set<String> COMPUTED = Set.of("points", "rank_world", "rank_continent", "targets", "years", "tribe_days", "friends");

    // Sets the counter behind the achievement so it shows exactly this level (0 takes it away). Achievements that
    // share the counter change with it.
    @Transactional
    public void setLevel(Account account, World world, String key, int level) {
        AchievementCatalog.Def d = AchievementCatalog.all().stream().filter(x -> x.key().equals(key)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown achievement: " + key));
        if (!d.tracked() || COMPUTED.contains(d.metric())) throw new IllegalArgumentException("This achievement can't be set by hand.");
        if (level < 0 || level > d.thresholds().length) throw new IllegalArgumentException("Level is 0 to " + d.thresholds().length);
        long now = counters.findByAccountIdAndWorldIdAndCounterKey(account.getId(), world.getId(), d.metric()).map(AchievementCounter::getValue).orElse(0L);
        long value = DAILY_REPEATS.contains(key) ? (level > 0 ? Math.max(now, 2) : Math.min(now, 1))
                : level == 0 ? 0 : d.thresholds()[level - 1];
        set(account, world, d.metric(), value);
        Map<String, Long> v = values(account, world);
        for (AchievementUnlock u : unlocks.findByAccountIdAndWorldId(account.getId(), world.getId())) {
            AchievementCatalog.Def ud = AchievementCatalog.all().stream().filter(x -> x.key().equals(u.getAchievementKey())).findFirst().orElse(null);
            if (ud != null && d.metric().equals(ud.metric()) && u.getUnlockLevel() > levelFor(ud, valueOf(ud, v))) unlocks.delete(u);
        }
        evaluate(account, world); // writes the unlock rows (the popup and the dates) for a raised level
        live.toAccount(account, world.getId(), LiveUpdates.ACHIEVEMENTS);
    }

    // ---- reading -------------------------------------------------------------------------------------------

    public record Entry(String key, String category, String group, String name, String description, String icon, boolean available,
                        int level, int maxLevel, long value, long[] thresholds, boolean lowerIsBetter, Instant unlockedAt, boolean editable) {}

    @Transactional(readOnly = true)
    public List<Entry> list(Account account, World world) {
        Map<String, Long> v = values(account, world);
        Map<String, Instant> latest = new HashMap<>();
        for (AchievementUnlock u : unlocks.findByAccountIdAndWorldId(account.getId(), world.getId())) {
            latest.merge(u.getAchievementKey(), u.getUnlockedAt(), (x, y) -> x.isAfter(y) ? x : y);
        }
        List<Entry> out = new ArrayList<>();
        for (AchievementCatalog.Def d : AchievementCatalog.all()) {
            long value = valueOf(d, v);
            int level = d.tracked() ? levelFor(d, value) : 0;
            out.add(new Entry(d.key(), d.category(), d.group(), d.name(), d.description(), d.icon(), d.tracked(), level,
                    d.maxLevel(), value, d.thresholds(), d.lowerIsBetter(), latest.get(d.key()), d.tracked() && !COMPUTED.contains(d.metric())));
        }
        return out;
    }

    public record Unseen(Long id, String key, String name, String description, String icon, int level, long threshold) {}

    // Only the highest new level of each achievement is returned; marks them shown.
    @Transactional
    public List<Unseen> takeUnseen(Account account, World world) {
        Map<String, AchievementUnlock> best = new LinkedHashMap<>();
        for (AchievementUnlock u : unlocks.findByAccountIdAndWorldIdAndSeenFalseOrderByUnlockedAtAsc(account.getId(), world.getId())) {
            best.merge(u.getAchievementKey(), u, (x, y) -> x.getUnlockLevel() >= y.getUnlockLevel() ? x : y);
            u.setSeen(true);
            unlocks.save(u);
        }
        List<Unseen> out = new ArrayList<>();
        for (AchievementUnlock u : best.values()) {
            AchievementCatalog.all().stream().filter(d -> d.key().equals(u.getAchievementKey())).findFirst().ifPresent(d ->
                    out.add(new Unseen(u.getId(), d.key(), d.name(), d.description(), d.icon(), u.getUnlockLevel(),
                            d.thresholds()[Math.min(u.getUnlockLevel(), d.thresholds().length) - 1])));
        }
        return out;
    }

    public record Standing(String player, boolean npc, int levels, int achievements) {}

    @Transactional(readOnly = true)
    public List<Standing> ranking(World world) {
        Map<Long, int[]> perAccount = new HashMap<>(); // levels, distinct achievements
        Set<String> seen = new HashSet<>();
        for (AchievementUnlock u : unlocks.findByWorldId(world.getId())) {
            int[] s = perAccount.computeIfAbsent(u.getAccountId(), k -> new int[2]);
            s[0]++;
            if (seen.add(u.getAccountId() + "#" + u.getAchievementKey())) s[1]++;
        }
        List<Standing> out = new ArrayList<>();
        for (var e : perAccount.entrySet()) {
            accounts.findById(e.getKey()).ifPresent(a -> out.add(new Standing(a.getUsername(), a.isNpc(), e.getValue()[0], e.getValue()[1])));
        }
        out.sort(Comparator.comparingInt(Standing::levels).reversed().thenComparing(Standing::player));
        return out;
    }

    @Transactional
    public void deleteWorldData(Long worldId) {
        counters.deleteByWorldId(worldId);
        unlocks.deleteByWorldId(worldId);
        dailyStats.deleteByWorldId(worldId);
    }

    @Transactional
    public void deleteAccountData(Long accountId) {
        counters.deleteByAccountId(accountId);
        unlocks.deleteByAccountId(accountId);
        dailyStats.deleteByAccountId(accountId);
    }
}
