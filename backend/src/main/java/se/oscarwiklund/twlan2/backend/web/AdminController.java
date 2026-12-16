package se.oscarwiklund.twlan2.backend.web;

import se.oscarwiklund.twlan2.backend.service.AdminService;
import se.oscarwiklund.twlan2.backend.service.AuthService;
import se.oscarwiklund.twlan2.backend.service.BackupService;
import se.oscarwiklund.twlan2.backend.service.MovementService;
import se.oscarwiklund.twlan2.backend.service.TribeService;
import se.oscarwiklund.twlan2.backend.web.dto.AdminDto.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Access is restricted to admin accounts by WebConfig's interceptor (403 otherwise).
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService admin;
    private final BackupService backups;
    private final AuthService auth;
    private final se.oscarwiklund.twlan2.backend.service.AdminLogService adminLog;
    private final MovementService movementService;

    public AdminController(AdminService admin, BackupService backups, AuthService auth,
                           se.oscarwiklund.twlan2.backend.service.AdminLogService adminLog, MovementService movementService) {
        this.adminLog = adminLog;
        this.movementService = movementService;
        this.auth = auth;
        this.admin = admin;
        this.backups = backups;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard() { return admin.dashboard(); }

    @PostMapping("/backup")
    public Backup backup() { return backups.create(); }

    @GetMapping("/backups/{name}")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> download(@PathVariable String name) {
        var file = backups.file(name);
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
                .body(new org.springframework.core.io.FileSystemResource(file));
    }

    // Applied at the next server start; the current state is backed up first.
    @PostMapping("/backups/{name}/restore")
    public Backup restore(@PathVariable String name) { return backups.scheduleRestore(name); }

    @DeleteMapping("/backups/restore")
    public java.util.Map<String, Boolean> cancelRestore() {
        backups.cancelRestore();
        return java.util.Map.of("cancelled", true);
    }

    public record ServerSettings(boolean registrationOpen) {}

    @GetMapping("/server-settings")
    public ServerSettings serverSettings() { return new ServerSettings(auth.registrationOpen()); }

    @PutMapping("/server-settings")
    public ServerSettings saveServerSettings(@RequestBody ServerSettings s) {
        auth.setRegistrationOpen(s.registrationOpen());
        return serverSettings();
    }

    @GetMapping("/catalog")
    public Catalog catalog() { return admin.catalog(); }

    // worlds
    @GetMapping("/worlds")
    public List<WorldRow> worlds() { return admin.listWorlds(); }

    @PostMapping("/worlds")
    public WorldRow createWorld(@RequestBody WorldRequest request) { return admin.createWorld(request); }

    public record CopyRequest(String name) {}

    @PostMapping("/worlds/{id}/copy")
    public WorldRow copyWorld(@PathVariable Long id, @RequestBody CopyRequest r) { return admin.copyWorld(id, r.name()); }

    @PutMapping("/worlds/{id}")
    public WorldRow updateWorld(@PathVariable Long id, @RequestBody WorldRequest request) { return admin.updateWorld(id, request); }

    @DeleteMapping("/worlds/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWorld(@PathVariable Long id) { admin.deleteWorld(id); }

    // Re-places every village of the world into one dense disc.
    @PostMapping("/worlds/{id}/compact")
    public se.oscarwiklund.twlan2.backend.service.AdminService.CompactResult compactWorld(@PathVariable Long id) { return admin.compactWorld(id); }

    // players / NPCs
    @GetMapping("/worlds/{id}/players")
    public List<Player> players(@PathVariable Long id) { return admin.players(id); }

    @PostMapping("/worlds/{id}/players/{accountId}/remove")
    public RemovePlayerResult removePlayer(@PathVariable Long id, @PathVariable Long accountId, @RequestBody RemovePlayerRequest request) {
        return admin.removePlayer(id, accountId, request);
    }

    @PostMapping("/worlds/{id}/npcs")
    public NpcResult createNpcs(@PathVariable Long id, @RequestBody NpcRequest request) { return admin.createNpcs(id, request); }

    // tribes
    @GetMapping("/worlds/{id}/tribes")
    public List<TribeService.AdminTribe> tribes(@PathVariable Long id) { return admin.tribes(id); }

    @PostMapping("/worlds/{id}/tribes/{tribeId}/disband")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disbandTribe(@PathVariable Long id, @PathVariable Long tribeId) { admin.disbandTribe(id, tribeId); }

    public record MemberRequest(Long accountId) {}

    @PostMapping("/worlds/{id}/tribes/{tribeId}/members")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addTribeMember(@PathVariable Long id, @PathVariable Long tribeId, @RequestBody MemberRequest request) {
        admin.addTribeMember(id, tribeId, request.accountId());
    }

    @DeleteMapping("/worlds/{id}/tribes/members/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeTribeMember(@PathVariable Long id, @PathVariable Long accountId) { admin.removeTribeMember(id, accountId); }

    // villages
    @GetMapping("/worlds/{id}/villages")
    public List<VillageRow> villages(@PathVariable Long id) { return admin.villages(id); }

    @PostMapping("/worlds/{id}/barbarians")
    public BarbarianResult createBarbarians(@PathVariable Long id, @RequestBody BarbarianRequest request) {
        return admin.createBarbarians(id, request);
    }

    // Random but rule-abiding villages (no Academy without Smithy 20, ...).
    @PostMapping("/worlds/{id}/barbarians/random")
    public RandomBarbarianResult createRandomBarbarians(@PathVariable Long id, @RequestBody RandomBarbarianRequest request) {
        return admin.createRandomBarbarians(id, request);
    }

    @PostMapping("/random-village-preview")
    public RandomLayout previewRandom(@RequestBody RandomPreviewRequest request) { return admin.previewRandom(request.development()); }

    @GetMapping("/villages/{id}")
    public VillageDetail village(@PathVariable Long id) { return admin.village(id); }

    @PutMapping("/villages/{id}")
    public VillageDetail updateVillage(@PathVariable Long id, @RequestBody VillageUpdate request) { return admin.updateVillage(id, request); }

    @PostMapping("/villages/{id}/finish-queues")
    public FinishResult finishQueues(@PathVariable Long id) { return admin.finishQueues(id); }

    @DeleteMapping("/villages/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteVillage(@PathVariable Long id) { admin.deleteVillage(id); }

    // accounts
    @GetMapping("/accounts")
    public List<AccountRow> accounts() { return admin.accounts(); }

    public record BanFlag(boolean banned) {}

    @PostMapping("/accounts/{id}/ban")
    public AccountRow setBanned(@PathVariable Long id, @RequestBody BanFlag flag) {
        return admin.setBanned(id, flag.banned(), AccountContext.get());
    }

    @GetMapping("/log")
    public java.util.List<se.oscarwiklund.twlan2.backend.domain.AdminLogEntry> log() { return adminLog.latest(); }

    @GetMapping("/worlds/{id}/movements")
    public java.util.List<MovementService.AdminMovement> movements(@PathVariable Long id) { return movementService.adminList(id); }

    // Attacks and support turn round where they are; troops on their way home arrive now.
    @PostMapping("/movements/{id}/recall")
    public java.util.Map<String, Boolean> recall(@PathVariable Long id) {
        movementService.adminRecall(id);
        return java.util.Map.of("recalled", true);
    }

    @PostMapping("/accounts/{id}/admin")
    public AccountRow setAdmin(@PathVariable Long id, @RequestBody AdminFlag flag) {
        return admin.setAdmin(id, flag.admin(), AccountContext.get());
    }

    @PostMapping("/accounts/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setPassword(@PathVariable Long id, @RequestBody PasswordRequest request) { admin.setPassword(id, request.password()); }

    @DeleteMapping("/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@PathVariable Long id) { admin.deleteAccount(id, AccountContext.get()); }
}
