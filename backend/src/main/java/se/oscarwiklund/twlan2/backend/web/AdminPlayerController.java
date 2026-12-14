package se.oscarwiklund.twlan2.backend.web;

import se.oscarwiklund.twlan2.backend.service.AdminPlayerService;
import se.oscarwiklund.twlan2.backend.web.dto.MailDto;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

// /api/admin/** is admin-only (WebConfig).
@RestController
@RequestMapping("/api/admin/worlds/{worldId}")
public class AdminPlayerController {

    public record IdsRequest(List<Long> ids) {}
    public record LevelRequest(int level) {}
    public record MailRequest(String subject, String body) {}

    private final AdminPlayerService admin;

    public AdminPlayerController(AdminPlayerService admin) {
        this.admin = admin;
    }

    @GetMapping("/players/{accountId}/data")
    public AdminPlayerService.PlayerData data(@PathVariable Long worldId, @PathVariable Long accountId) { return admin.data(worldId, accountId); }

    @PostMapping("/players/{accountId}/reports/delete")
    public Map<String, Integer> deleteReports(@PathVariable Long worldId, @PathVariable Long accountId, @RequestBody IdsRequest r) {
        return Map.of("deleted", admin.deleteReports(worldId, accountId, r.ids()));
    }

    @GetMapping("/players/{accountId}/mail/{threadId}")
    public List<MailDto.Message> mail(@PathVariable Long worldId, @PathVariable Long accountId, @PathVariable Long threadId) {
        return admin.messages(worldId, accountId, threadId);
    }

    @DeleteMapping("/players/{accountId}/mail/{threadId}")
    public Map<String, Boolean> deleteMail(@PathVariable Long worldId, @PathVariable Long accountId, @PathVariable Long threadId) {
        admin.deleteMail(worldId, accountId, threadId);
        return Map.of("deleted", true);
    }

    @PutMapping("/players/{accountId}/achievements/{key}")
    public Map<String, Boolean> setAchievement(@PathVariable Long worldId, @PathVariable Long accountId, @PathVariable String key, @RequestBody LevelRequest r) {
        admin.setAchievement(worldId, accountId, key, r.level());
        return Map.of("ok", true);
    }

    @PostMapping("/mail")
    public Map<String, Integer> announce(@PathVariable Long worldId, @RequestBody MailRequest r) {
        return Map.of("recipients", admin.announce(worldId, AccountContext.get(), r.subject(), r.body()));
    }
}
