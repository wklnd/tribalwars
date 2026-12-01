package se.oscarwiklund.twlan2.backend.web;

import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.domain.ItemType;
import se.oscarwiklund.twlan2.backend.service.AuthService;
import se.oscarwiklund.twlan2.backend.service.InventoryService;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

@RestController
public class InventoryController {

    // amount 0 = an item shown only for its description (a chest's content).
    public record ItemDto(String code, String name, String category, String text, int amount, boolean fresh) {}
    public record ChangeDto(String code, String name, int delta, String reason, Instant at) {}
    public record InventoryDto(List<ItemDto> items, List<String> categories) {}
    public record ChestDto(int day, boolean opened, boolean unlocked, ItemDto item, int amount) {}
    public record DailyDto(LocalDate resetsOn, List<ChestDto> chests) {}
    public record UseRequest(String code) {}

    private final InventoryService inventory;
    private final GameFacade gameFacade;

    public InventoryController(InventoryService inventory, GameFacade gameFacade) {
        this.inventory = inventory;
        this.gameFacade = gameFacade;
    }

    private Account me() {
        Account a = AccountContext.get();
        if (a == null) throw new AuthService.AuthException("Please log in.");
        return a;
    }

    static ItemDto dto(ItemType t, int amount, boolean fresh) {
        return new ItemDto(t.name(), t.label, t.category.label, t.text, amount, fresh);
    }

    @GetMapping("/api/inventory")
    public InventoryDto list() {
        List<ItemDto> list = inventory.list(me(), gameFacade.currentWorld()).stream()
                .map(r -> dto(ItemType.parse(r.getCode()), r.getAmount(), r.isFresh())).toList();
        return new InventoryDto(list, Arrays.stream(ItemType.Category.values()).map(c -> c.label).toList());
    }

    @GetMapping("/api/inventory/changes")
    public List<ChangeDto> changes() {
        return inventory.recentChanges(me(), gameFacade.currentWorld()).stream()
                .map(c -> new ChangeDto(c.getCode(), ItemType.parse(c.getCode()).label, c.getDelta(), c.getReason(), c.getHappenedAt())).toList();
    }

    @PostMapping("/api/inventory/seen")
    public InventoryDto seen(@RequestBody UseRequest body) {
        inventory.markSeen(me(), gameFacade.currentWorld(), ItemType.parse(body.code()));
        return list();
    }

    // a boost lands on the open village (X-Village-Id)
    @PostMapping("/api/inventory/use")
    public InventoryDto use(@RequestBody UseRequest body) {
        inventory.use(me(), gameFacade.currentWorld(), ItemType.parse(body.code()), gameFacade.playerHomeVillage().getId());
        return list();
    }

    @GetMapping("/api/daily-bonus")
    public DailyDto daily() {
        InventoryService.DailyState s = inventory.daily(me(), gameFacade.currentWorld());
        List<ChestDto> chests = new java.util.ArrayList<>();
        for (int day = 1; day <= InventoryService.DAYS; day++) {
            InventoryService.Reward r = InventoryService.REWARDS.get(day - 1);
            ItemDto item = r.item() == null
                    ? new ItemDto(null, "Village boost (random)", ItemType.Category.BOOSTS.label, "One random permanent village boost.", 0, false)
                    : dto(r.item(), 0, false);
            chests.add(new ChestDto(day, (s.opened() & (1 << (day - 1))) != 0, day <= s.unlocked(), item, r.amount()));
        }
        return new DailyDto(s.resetsOn(), chests);
    }

    @PostMapping("/api/daily-bonus/{day}")
    public ItemDto open(@PathVariable int day) {
        return dto(inventory.open(me(), gameFacade.currentWorld(), day), 1, true);
    }
}
