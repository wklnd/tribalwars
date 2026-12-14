package se.oscarwiklund.twlan2.backend.service;

import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.domain.CombatReport;
import se.oscarwiklund.twlan2.backend.domain.World;
import se.oscarwiklund.twlan2.backend.live.LiveUpdates;
import se.oscarwiklund.twlan2.backend.repo.AccountRepository;
import se.oscarwiklund.twlan2.backend.repo.CombatReportRepository;
import se.oscarwiklund.twlan2.backend.repo.WorldRepository;
import se.oscarwiklund.twlan2.backend.web.dto.MailDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

// Admin panel: one player's reports, mail and achievements in a world, and the announcement to every player.
@Service
public class AdminPlayerService {

    public record ReportRow(Long id, Instant at, String category, String outcome, String attacker, String defender, boolean defenderView) {}
    public record PlayerData(Long accountId, String name, boolean npc, List<ReportRow> reports, List<MailService.AdminThread> mail,
                             List<AchievementService.Entry> achievements) {}

    private final WorldRepository worlds;
    private final AccountRepository accounts;
    private final CombatReportRepository reports;
    private final MailService mail;
    private final AchievementService achievements;
    private final LiveUpdates live;

    public AdminPlayerService(WorldRepository worlds, AccountRepository accounts, CombatReportRepository reports, MailService mail,
                              AchievementService achievements, LiveUpdates live) {
        this.worlds = worlds;
        this.accounts = accounts;
        this.reports = reports;
        this.mail = mail;
        this.achievements = achievements;
        this.live = live;
    }

    private World world(Long id) { return worlds.findById(id).orElseThrow(() -> new IllegalArgumentException("Unknown world " + id)); }
    private Account account(Long id) { return accounts.findById(id).orElseThrow(() -> new IllegalArgumentException("Unknown account " + id)); }

    @Transactional(readOnly = true)
    public PlayerData data(Long worldId, Long accountId) {
        World w = world(worldId);
        Account a = account(accountId);
        List<ReportRow> rs = reports.findByWorldIdAndAccountIdOrderByOccurredAtDesc(w.getId(), a.getId()).stream()
                .map(r -> new ReportRow(r.getId(), r.getOccurredAt(), ReportService.category(r.getDetail()),
                        r.getOutcome() == null ? null : r.getOutcome().name(),
                        name(r.getAttackerPlayer(), r.getAttackerVillageName()), name(r.getDefenderPlayer(), r.getDefenderVillageName()),
                        r.isDefenderView())).toList();
        return new PlayerData(a.getId(), a.getUsername(), a.isNpc(), rs, mail.threadsOf(a, w), achievements.list(a, w));
    }

    private static String name(String player, String village) {
        return (player == null || player.isBlank() ? "" : player + ": ") + (village == null ? "?" : village);
    }

    // ids null or empty = every report of the player in this world.
    @Transactional
    public int deleteReports(Long worldId, Long accountId, List<Long> ids) {
        World w = world(worldId);
        Account a = account(accountId);
        List<CombatReport> doomed = ids == null || ids.isEmpty()
                ? reports.findByWorldIdAndAccountIdOrderByOccurredAtDesc(w.getId(), a.getId())
                : reports.findByIdInAndWorldIdAndAccountId(ids, w.getId(), a.getId());
        reports.deleteAll(doomed);
        live.toAccount(a, w.getId(), LiveUpdates.REPORTS);
        return doomed.size();
    }

    @Transactional(readOnly = true)
    public List<MailDto.Message> messages(Long worldId, Long accountId, Long threadId) {
        return mail.messagesOf(account(accountId), world(worldId), threadId);
    }

    // Removes the conversation from this player's mail only (it is gone for good once nobody has it any more).
    @Transactional
    public void deleteMail(Long worldId, Long accountId, Long threadId) {
        Account a = account(accountId);
        World w = world(worldId);
        mail.delete(a, w, List.of(threadId));
        live.toAccount(a, w.getId(), LiveUpdates.MAIL);
    }

    @Transactional
    public void setAchievement(Long worldId, Long accountId, String key, int level) {
        achievements.setLevel(account(accountId), world(worldId), key, level);
    }

    @Transactional
    public int announce(Long worldId, Account sender, String subject, String body) {
        return mail.sendToAll(sender, world(worldId), subject, body);
    }
}
