package se.oscarwiklund.twlan2.backend.web;

import se.oscarwiklund.twlan2.backend.domain.UnitType;
import se.oscarwiklund.twlan2.backend.domain.Village;
import se.oscarwiklund.twlan2.backend.repo.VillageRepository;
import se.oscarwiklund.twlan2.backend.service.MovementService;
import se.oscarwiklund.twlan2.backend.service.ReportStateService;
import se.oscarwiklund.twlan2.backend.service.SupportService;
import se.oscarwiklund.twlan2.backend.domain.BuildingType;
import se.oscarwiklund.twlan2.backend.web.dto.AttackRequest;
import se.oscarwiklund.twlan2.backend.web.dto.ReportDto;
import se.oscarwiklund.twlan2.backend.web.dto.VillageStateDto;
import org.springframework.web.bind.annotation.*;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@RestController
public class AttackController {

    private final MovementService movementService;
    private final GameFacade gameFacade;
    private final VillageRepository villageRepository;
    private final SupportService supportService;
    private final ReportStateService reportState;

    public AttackController(MovementService movementService, GameFacade gameFacade, VillageRepository villageRepository,
                            SupportService supportService, ReportStateService reportState) {
        this.reportState = reportState;
        this.supportService = supportService;
        this.movementService = movementService;
        this.gameFacade = gameFacade;
        this.villageRepository = villageRepository;
    }

    @PostMapping("/api/village/attack")
    public VillageStateDto attack(@RequestBody AttackRequest request) {
        return send(request, false);
    }

    // Sends troops to another village of the player.
    @PostMapping("/api/village/support")
    public VillageStateDto support(@RequestBody AttackRequest request) {
        return send(request, true);
    }

    public record WithdrawRequest(Long armyId, Map<String, Integer> units) {}

    // The owner takes troops (all when units is missing) back from a tribe-mate's village.
    @PostMapping("/api/village/support/withdraw")
    public VillageStateDto withdraw(@RequestBody WithdrawRequest request) {
        Map<UnitType, Integer> units = null;
        if (request.units() != null) {
            units = new EnumMap<>(UnitType.class);
            for (var e : request.units().entrySet()) units.put(UnitType.valueOf(e.getKey()), e.getValue());
        }
        supportService.withdraw(se.oscarwiklund.twlan2.backend.web.AccountContext.get(), request.armyId(), units);
        return gameFacade.toDto(gameFacade.playerHomeVillage());
    }

    public record SendBackRequest(Long armyId) {}

    // The host sends a guest army back home.
    @PostMapping("/api/village/support/sendback")
    public VillageStateDto sendBack(@RequestBody SendBackRequest request) {
        supportService.sendBack(se.oscarwiklund.twlan2.backend.web.AccountContext.get(), request.armyId());
        return gameFacade.toDto(gameFacade.playerHomeVillage());
    }

    public record CancelRequest(Long movementId) {}

    // Calls an own attack or support off within its first minutes: the troops turn round.
    @PostMapping("/api/village/command/cancel")
    public VillageStateDto cancel(@RequestBody CancelRequest request) {
        movementService.cancel(se.oscarwiklund.twlan2.backend.web.AccountContext.get(), request.movementId());
        return gameFacade.toDto(gameFacade.playerHomeVillage());
    }

    public record RenameRequest(Long movementId, boolean incoming, String label) {}

    // Names a command in the own list (blank = back to the default name).
    @PostMapping("/api/village/command/rename")
    public VillageStateDto rename(@RequestBody RenameRequest request) {
        movementService.rename(se.oscarwiklund.twlan2.backend.web.AccountContext.get(), request.movementId(), request.incoming(), request.label());
        return gameFacade.toDto(gameFacade.playerHomeVillage());
    }

    private VillageStateDto send(AttackRequest request, boolean support) {
        Village origin = gameFacade.playerHomeVillage();
        Village target = villageRepository.findById(request.targetVillageId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown target village"));

        if (target.getWorld() == null || !target.getWorld().getId().equals(origin.getWorld().getId())) {
            throw new IllegalArgumentException("Target village is in another world");
        }
        Map<UnitType, Integer> units = new EnumMap<>(UnitType.class);
        if (request.units() != null) {
            request.units().forEach((type, count) -> units.put(UnitType.valueOf(type), count));
        }

        var m = support ? movementService.sendSupport(origin, target, units)
                : movementService.sendAttack(origin, target, units,
                        request.catapultTarget() == null || request.catapultTarget().isBlank() ? null : BuildingType.valueOf(request.catapultTarget()));
        if (request.label() != null) movementService.nameNewCommand(m.getId(), request.label());
        return gameFacade.toDto(origin);
    }

    @GetMapping("/api/reports")
    public List<ReportDto> reports() {
        return gameFacade.listReports();
    }

    public record ReportIdsRequest(List<Long> ids) {}
    public record SeenRequest(Long id) {}

    // Opened reports and the newest one seen in the list, so they follow the player to another device.
    @GetMapping("/api/reports/state")
    public ReportStateService.State reportState() {
        return reportState.state(AccountContext.get().getId(), gameFacade.currentWorld().getId());
    }

    @PostMapping("/api/reports/read")
    public ReportStateService.State markRead(@RequestBody ReportIdsRequest request) {
        return reportState.markRead(AccountContext.get().getId(), gameFacade.currentWorld().getId(), request.ids());
    }

    @PostMapping("/api/reports/seen")
    public ReportStateService.State markSeen(@RequestBody SeenRequest request) {
        return reportState.markSeen(AccountContext.get().getId(), gameFacade.currentWorld().getId(), request.id());
    }

    public record TitleRequest(String title) {}
    public record FolderRequest(String name) {}
    public record MoveRequest(List<Long> ids, Long folderId) {}
    public record PublishRequest(List<Long> ids, boolean publish) {}
    public record ForwardRequest(List<Long> ids, String to) {}
    public record ForwardResult(int forwarded) {}

    private Long me() { return AccountContext.get().getId(); }
    private Long world() { return gameFacade.currentWorld().getId(); }

    @PutMapping("/api/reports/{id}/title")
    public ReportStateService.State rename(@PathVariable Long id, @RequestBody TitleRequest r) { return reportState.rename(me(), world(), id, r.title()); }

    @PostMapping("/api/reports/folders")
    public ReportStateService.State createFolder(@RequestBody FolderRequest r) { return reportState.createFolder(me(), world(), r.name()); }

    @DeleteMapping("/api/reports/folders/{id}")
    public ReportStateService.State deleteFolder(@PathVariable Long id) { return reportState.deleteFolder(me(), world(), id); }

    @PostMapping("/api/reports/move")
    public ReportStateService.State move(@RequestBody MoveRequest r) { return reportState.move(me(), world(), r.ids(), r.folderId()); }

    @PostMapping("/api/reports/publish")
    public ReportStateService.State publish(@RequestBody PublishRequest r) { return reportState.publish(me(), world(), r.ids(), r.publish()); }

    @PostMapping("/api/reports/forward")
    public ForwardResult forward(@RequestBody ForwardRequest r) {
        return new ForwardResult(reportState.forward(AccountContext.get(), gameFacade.currentWorld(), r.ids(), r.to()));
    }

    // Any logged-in player with the link.
    @GetMapping("/api/reports/public/{token}")
    public ReportDto publicReport(@PathVariable String token) { return gameFacade.publicReport(token); }

    public record DeleteReportsRequest(List<Long> ids) {}
    public record DeleteReportsResult(int deleted) {}

    // Deletes the logged-in player's own reports; ids of reports that aren't theirs are ignored.
    @PostMapping("/api/reports/delete")
    public DeleteReportsResult deleteReports(@RequestBody DeleteReportsRequest request) {
        return new DeleteReportsResult(gameFacade.deleteReports(request.ids()));
    }
}
