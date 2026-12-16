package se.oscarwiklund.twlan2.backend.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.CombatReport;
import se.oscarwiklund.twlan2.backend.domain.ReportRead;
import se.oscarwiklund.twlan2.backend.domain.ReportSeen;
import se.oscarwiklund.twlan2.backend.repo.CombatReportRepository;
import se.oscarwiklund.twlan2.backend.repo.ReportReadRepository;
import se.oscarwiklund.twlan2.backend.repo.ReportSeenRepository;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Which reports a player has opened and how far they have seen the list, per world.
@Service
public class ReportStateService {

    public record State(List<Long> read, Long seen) {}

    private final ReportReadRepository reads;
    private final ReportSeenRepository seen;
    private final CombatReportRepository reports;

    public ReportStateService(ReportReadRepository reads, ReportSeenRepository seen, CombatReportRepository reports) {
        this.reads = reads;
        this.seen = seen;
        this.reports = reports;
    }

    @Transactional(readOnly = true)
    public State state(Long accountId, Long worldId) {
        return new State(reads.idsOf(accountId), seen.findByAccountIdAndWorldId(accountId, worldId).map(ReportSeen::getSeenId).orElse(null));
    }

    // Only the player's own reports in this world; at most 1000 at a time.
    @Transactional
    public State markRead(Long accountId, Long worldId, List<Long> ids) {
        if (ids != null && !ids.isEmpty()) {
            if (ids.size() > 1000) throw new IllegalArgumentException("At most 1000 reports at a time.");
            Set<Long> already = new HashSet<>(reads.idsOf(accountId));
            for (CombatReport r : reports.findByIdInAndWorldIdAndAccountId(ids, worldId, accountId)) {
                if (already.add(r.getId())) reads.save(new ReportRead(r.getId(), accountId));
            }
        }
        return state(accountId, worldId);
    }

    @Transactional
    public State markSeen(Long accountId, Long worldId, Long id) {
        ReportSeen s = seen.findByAccountIdAndWorldId(accountId, worldId).orElseGet(() -> new ReportSeen(accountId, worldId));
        if (id != null && (s.getSeenId() == null || id > s.getSeenId())) {
            s.setSeenId(id);
            seen.save(s);
        }
        return state(accountId, worldId);
    }
}
