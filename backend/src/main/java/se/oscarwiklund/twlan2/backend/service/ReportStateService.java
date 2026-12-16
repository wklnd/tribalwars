package se.oscarwiklund.twlan2.backend.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.*;
import se.oscarwiklund.twlan2.backend.repo.*;
import se.oscarwiklund.twlan2.backend.live.LiveUpdates;

import java.security.SecureRandom;
import java.util.*;

// Which reports a player has opened and how far they have seen the list, per world; plus own titles, folders,
// public links and forwarding (report_meta / report_folder).
@Service
public class ReportStateService {

    public record Folder(Long id, String name) {}
    public record State(List<Long> read, Long seen, Map<Long, String> titles, List<Folder> folders, Map<Long, Long> folderOf,
                        Map<Long, String> publicTokens, Map<Long, String> forwardedFrom) {}

    private static final int MAX_FOLDERS = 20;
    private static final int MAX_AT_ONCE = 100;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ReportReadRepository reads;
    private final ReportSeenRepository seen;
    private final CombatReportRepository reports;
    private final ReportMetaRepository metas;
    private final ReportFolderRepository folders;
    private final AccountRepository accounts;
    private final VillageRepository villages;
    private final LiveUpdates live;

    public ReportStateService(ReportReadRepository reads, ReportSeenRepository seen, CombatReportRepository reports,
                              ReportMetaRepository metas, ReportFolderRepository folders, AccountRepository accounts,
                              VillageRepository villages, LiveUpdates live) {
        this.reads = reads;
        this.seen = seen;
        this.reports = reports;
        this.metas = metas;
        this.folders = folders;
        this.accounts = accounts;
        this.villages = villages;
        this.live = live;
    }

    @Transactional(readOnly = true)
    public State state(Long accountId, Long worldId) {
        Map<Long, String> titles = new HashMap<>(), tokens = new HashMap<>(), from = new HashMap<>();
        Map<Long, Long> folderOf = new HashMap<>();
        for (ReportMeta m : metas.findByAccountId(accountId)) {
            if (m.getTitle() != null) titles.put(m.getReportId(), m.getTitle());
            if (m.getFolderId() != null) folderOf.put(m.getReportId(), m.getFolderId());
            if (m.getPublicToken() != null) tokens.put(m.getReportId(), m.getPublicToken());
            if (m.getForwardedFrom() != null) from.put(m.getReportId(), m.getForwardedFrom());
        }
        List<Folder> own = folders.findByAccountIdAndWorldIdOrderByIdAsc(accountId, worldId).stream().map(f -> new Folder(f.getId(), f.getName())).toList();
        return new State(reads.idsOf(accountId), seen.findByAccountIdAndWorldId(accountId, worldId).map(ReportSeen::getSeenId).orElse(null),
                titles, own, folderOf, tokens, from);
    }

    private List<CombatReport> mine(Long accountId, Long worldId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) throw new IllegalArgumentException("No reports selected.");
        if (ids.size() > MAX_AT_ONCE) throw new IllegalArgumentException("At most " + MAX_AT_ONCE + " reports at a time.");
        return reports.findByIdInAndWorldIdAndAccountId(ids, worldId, accountId);
    }

    private ReportMeta meta(CombatReport r) {
        return metas.findById(r.getId()).orElseGet(() -> new ReportMeta(r.getId(), r.getAccountId()));
    }

    // A blank title brings back the generated subject.
    @Transactional
    public State rename(Long accountId, Long worldId, Long id, String title) {
        String t = title == null ? "" : title.trim();
        if (t.length() > 80) throw new IllegalArgumentException("The title may have at most 80 characters.");
        for (CombatReport r : mine(accountId, worldId, List.of(id))) {
            ReportMeta m = meta(r);
            m.setTitle(t.isEmpty() ? null : t);
            metas.save(m);
        }
        return state(accountId, worldId);
    }

    @Transactional
    public State createFolder(Long accountId, Long worldId, String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || n.length() > 40) throw new IllegalArgumentException("Folder names need 1-40 characters.");
        List<ReportFolder> own = folders.findByAccountIdAndWorldIdOrderByIdAsc(accountId, worldId);
        if (own.size() >= MAX_FOLDERS) throw new IllegalArgumentException("You can have at most " + MAX_FOLDERS + " folders.");
        if (own.stream().anyMatch(f -> f.getName().equalsIgnoreCase(n))) throw new IllegalArgumentException("A folder with that name already exists.");
        ReportFolder f = new ReportFolder();
        f.setAccountId(accountId);
        f.setWorldId(worldId);
        f.setName(n);
        folders.save(f);
        return state(accountId, worldId);
    }

    // Its reports stay, outside any folder.
    @Transactional
    public State deleteFolder(Long accountId, Long worldId, Long folderId) {
        ReportFolder f = folders.findById(folderId).filter(x -> x.getAccountId().equals(accountId)).orElseThrow(() -> new IllegalArgumentException("Folder not found."));
        for (ReportMeta m : metas.findByFolderId(f.getId())) {
            m.setFolderId(null);
            metas.save(m);
        }
        folders.delete(f);
        return state(accountId, worldId);
    }

    // folderId null takes them out of their folder.
    @Transactional
    public State move(Long accountId, Long worldId, List<Long> ids, Long folderId) {
        if (folderId != null && folders.findById(folderId).filter(f -> f.getAccountId().equals(accountId) && f.getWorldId().equals(worldId)).isEmpty()) {
            throw new IllegalArgumentException("Folder not found.");
        }
        for (CombatReport r : mine(accountId, worldId, ids)) {
            ReportMeta m = meta(r);
            m.setFolderId(folderId);
            metas.save(m);
        }
        return state(accountId, worldId);
    }

    // A public report can be opened by any logged-in player with its link.
    @Transactional
    public State publish(Long accountId, Long worldId, List<Long> ids, boolean on) {
        for (CombatReport r : mine(accountId, worldId, ids)) {
            ReportMeta m = meta(r);
            if (on && m.getPublicToken() == null) m.setPublicToken(token());
            if (!on) m.setPublicToken(null);
            metas.save(m);
        }
        return state(accountId, worldId);
    }

    private static String token() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 16; i++) b.append("abcdefghijkmnpqrstuvwxyz23456789".charAt(RANDOM.nextInt(32)));
        return b.toString();
    }

    @Transactional(readOnly = true)
    public Optional<CombatReport> publicReport(String token) {
        return metas.findByPublicToken(token).flatMap(m -> reports.findById(m.getReportId()));
    }

    // Copies the reports into the other player's list, marked with the sender's name.
    @Transactional
    public int forward(Account me, World world, List<Long> ids, String to) {
        Account target = accounts.findByUsernameLower(to == null ? "" : to.trim().toLowerCase())
                .filter(a -> !villages.findByWorldAndOwner(world, a).isEmpty())
                .orElseThrow(() -> new IllegalArgumentException("Player not found in this world."));
        if (target.getId().equals(me.getId())) throw new IllegalArgumentException("You cannot forward reports to yourself.");
        List<CombatReport> list = mine(me.getId(), world.getId(), ids);
        for (CombatReport r : list) {
            CombatReport copy = reports.save(r.copyFor(target.getId()));
            ReportMeta m = new ReportMeta(copy.getId(), target.getId());
            m.setForwardedFrom(me.getUsername());
            metas.save(m);
        }
        if (!list.isEmpty()) live.toAccount(target, world.getId(), LiveUpdates.REPORTS);
        return list.size();
    }

    // Called when reports are deleted.
    @Transactional
    public void forget(Collection<Long> reportIds) {
        metas.deleteAllById(reportIds);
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
