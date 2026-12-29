package se.oscarwiklund.twlan2.backend.service;

import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

// Inventory (items per player and world) and the daily login bonus that fills it.
@Service
public class InventoryService {

    public static final int DAYS = 9;

    // Day n's chest (index n-1); null item = a random village boost (the golden chest).
    public record Reward(ItemType item, int amount) {}
    public static final List<Reward> REWARDS = List.of(
            new Reward(ItemType.RES_1, 1), new Reward(ItemType.RES_1, 2), new Reward(ItemType.RES_5, 1),
            new Reward(ItemType.RES_1, 3), new Reward(ItemType.RES_5, 1), new Reward(ItemType.RES_5, 2),
            new Reward(ItemType.RES_10, 1), new Reward(ItemType.RES_10, 1), new Reward(null, 1));

    // unlocked = how many chests may be opened so far in this cycle (day of the cycle, 1-9).
    public record DailyState(LocalDate resetsOn, int unlocked, int opened) {}

    private final InventoryItemRepository items;
    private final InventoryChangeRepository changes;
    private final DailyBonusRepository daily;
    private final VillageRepository villages;
    private final VillageService villageService;

    public InventoryService(InventoryItemRepository items, InventoryChangeRepository changes, DailyBonusRepository daily,
                            VillageRepository villages, VillageService villageService) {
        this.items = items;
        this.changes = changes;
        this.daily = daily;
        this.villages = villages;
        this.villageService = villageService;
    }

    // A player's first look at the inventory brings the welcome package.
    @Transactional
    public List<InventoryItem> list(Account a, World w) {
        if (!changes.existsByAccountIdAndWorldId(a.getId(), w.getId())) give(a, w, ItemType.WELCOME, 1, "Welcome");
        return items.findByAccountIdAndWorldIdOrderById(a.getId(), w.getId());
    }

    @Transactional(readOnly = true)
    public List<InventoryChange> recentChanges(Account a, World w) {
        return changes.findTop50ByAccountIdAndWorldIdOrderByIdDesc(a.getId(), w.getId());
    }

    public long newCount(Account a, World w) {
        return a == null || w == null ? 0 : items.countByAccountIdAndWorldIdAndFreshTrue(a.getId(), w.getId());
    }

    @Transactional
    public void give(Account a, World w, ItemType type, int amount, String reason) {
        InventoryItem row = items.findByAccountIdAndWorldIdAndCode(a.getId(), w.getId(), type.name()).orElseGet(() -> {
            InventoryItem n = new InventoryItem();
            n.setAccountId(a.getId());
            n.setWorldId(w.getId());
            n.setCode(type.name());
            return n;
        });
        row.setAmount(row.getAmount() + amount);
        row.setFresh(true);
        items.save(row);
        log(a, w, type, amount, reason);
    }

    @Transactional
    public void markSeen(Account a, World w, ItemType type) {
        items.findByAccountIdAndWorldIdAndCode(a.getId(), w.getId(), type.name()).ifPresent(r -> r.setFresh(false));
    }

    // Resource packages go to every village of the player in this world (capped by each warehouse);
    // a boost goes to `village`, once per village.
    @Transactional
    public void use(Account a, World w, ItemType type, Long villageId) {
        Village village = villages.findById(villageId).orElseThrow();
        InventoryItem row = items.findByAccountIdAndWorldIdAndCode(a.getId(), w.getId(), type.name())
                .filter(r -> r.getAmount() > 0).orElseThrow(() -> new IllegalArgumentException("You don't own that item."));
        if (type.bit >= 0) {
            if (ItemType.has(village, type)) throw new IllegalArgumentException("This village already has that boost.");
            villageService.settleResources(village); // production so far at the old rate
            village.setItemBoosts((village.getItemBoosts() == null ? 0 : village.getItemBoosts()) | (1 << type.bit));
        } else {
            for (Village v : villages.findByWorldAndOwner(w, a)) {
                villageService.settleResources(v);
                int cap = villageService.warehouseCapacity(v);
                double add = cap * type.share;
                v.setWood(Math.min(cap, v.getWood() + add));
                v.setClay(Math.min(cap, v.getClay() + add));
                v.setIron(Math.min(cap, v.getIron() + add));
            }
        }
        row.setFresh(false);
        if (row.getAmount() == 1) items.delete(row);
        else row.setAmount(row.getAmount() - 1);
        log(a, w, type, -1, "Used");
    }

    // ---- daily bonus ----------------------------------------------------------------------------------------------------

    @Transactional
    public DailyState daily(Account a, World w) {
        DailyBonus d = cycle(a, w);
        return new DailyState(d.getCycleStart().plusDays(DAYS), unlocked(d), d.getOpened());
    }

    // How many chests of the current cycle can be opened right now: unlocked and not opened yet (the menu badge).
    @Transactional
    public int claimableChests(Account a, World w) {
        if (a == null || w == null) return 0;
        DailyBonus d = cycle(a, w);
        int unlocked = unlocked(d);
        return unlocked - Integer.bitCount(d.getOpened() & ((1 << unlocked) - 1));
    }

    // Any unlocked chest of the cycle can be opened, once; returns what it held.
    @Transactional
    public ItemType open(Account a, World w, int day) {
        DailyBonus d = cycle(a, w);
        if (day < 1 || day > unlocked(d)) throw new IllegalArgumentException("This chest can't be opened yet.");
        if ((d.getOpened() & (1 << (day - 1))) != 0) throw new IllegalArgumentException("This chest is already open.");
        d.setOpened(d.getOpened() | (1 << (day - 1)));
        Reward r = REWARDS.get(day - 1);
        ItemType item = r.item() != null ? r.item() : randomBoost();
        give(a, w, item, r.amount(), "Daily bonus, day " + day);
        return item;
    }

    static ItemType randomBoost() {
        List<ItemType> boosts = java.util.Arrays.stream(ItemType.values()).filter(t -> t.bit >= 0).toList();
        return boosts.get(ThreadLocalRandom.current().nextInt(boosts.size()));
    }

    private static int unlocked(DailyBonus d) {
        return (int) Math.min(DAYS, ChronoUnit.DAYS.between(d.getCycleStart(), LocalDate.now()) + 1);
    }

    // The current cycle; a new one starts the day after the last one ended (or on the first visit).
    private DailyBonus cycle(Account a, World w) {
        DailyBonus d = daily.findByAccountIdAndWorldId(a.getId(), w.getId()).orElseGet(() -> {
            DailyBonus n = new DailyBonus();
            n.setAccountId(a.getId());
            n.setWorldId(w.getId());
            n.setCycleStart(LocalDate.now());
            return daily.save(n);
        });
        if (!LocalDate.now().isBefore(d.getCycleStart().plusDays(DAYS))) {
            d.setCycleStart(LocalDate.now());
            d.setOpened(0);
        }
        return d;
    }

    private void log(Account a, World w, ItemType type, int delta, String reason) {
        InventoryChange c = new InventoryChange();
        c.setAccountId(a.getId());
        c.setWorldId(w.getId());
        c.setCode(type.name());
        c.setDelta(delta);
        c.setReason(reason);
        c.setHappenedAt(Instant.now());
        changes.save(c);
    }
}
