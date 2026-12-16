package se.oscarwiklund.twlan2.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import se.oscarwiklund.twlan2.backend.web.dto.AdminDto.Backup;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.DriverManager;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

// H2 online backups of the whole save into game.backup-dir (Docker: /data/backups, on the volume). A restore can't
// swap the open database, so it is only marked here and applied by applyPendingRestore at the next start.
@Service
public class BackupService {

    private static final Logger LOG = LoggerFactory.getLogger(BackupService.class);
    private static final Pattern NAME = Pattern.compile("twlan-\\d{8}-\\d{6}(-before-restore|-auto)?\\.zip");
    private static final String PENDING = "restore-pending";

    private final JdbcTemplate jdbc;
    private final Path dir;
    private final Path dbFile;
    private final int autoKeep;
    private final boolean autoOn;

    public BackupService(JdbcTemplate jdbc, Environment env) {
        this.jdbc = jdbc;
        this.dir = dir(env);
        this.dbFile = dbFile(env);
        this.autoKeep = env.getProperty("game.auto-backup-keep", Integer.class, 7);
        this.autoOn = env.getProperty("game.auto-backup-hours", Double.class, 24.0) > 0;
    }

    // Every game.auto-backup-hours (0 = off); only the newest game.auto-backup-keep automatic ones stay.
    @Scheduled(fixedDelayString = "#{T(java.lang.Math).max(60000, T(java.lang.Math).round(${game.auto-backup-hours:24} * 3600000))}", initialDelay = 3_600_000)
    public void autoBackup() {
        if (!autoOn || dbFile == null) return;
        try {
            Backup b = create("-auto");
            LOG.info("Automatic backup {} ({} bytes)", b.name(), b.sizeBytes());
            List<Backup> autos = list().stream().filter(x -> x.name().endsWith("-auto.zip")).toList();
            for (Backup old : autos.subList(Math.min(autos.size(), Math.max(1, autoKeep)), autos.size())) Files.deleteIfExists(dir.resolve(old.name()));
        } catch (Exception e) {
            LOG.error("Automatic backup failed", e);
        }
    }

    static Path dir(Environment env) {
        return Path.of(env.getProperty("game.backup-dir", "backups"));
    }

    // jdbc:h2:file:./data/twlan2;AUTO_SERVER=TRUE -> ./data/twlan2.mv.db; null for an in-memory database.
    static Path dbFile(Environment env) {
        String url = env.getProperty("spring.datasource.url", "");
        if (!url.startsWith("jdbc:h2:file:")) return null;
        return Path.of(url.substring("jdbc:h2:file:".length()).split(";")[0] + ".mv.db");
    }

    public long dbSize() {
        try {
            return dbFile != null && Files.exists(dbFile) ? Files.size(dbFile) : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    public Backup create() { return create(""); }

    private Backup create(String suffix) {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create the backup folder", e);
        }
        String name = "twlan-" + LocalDateTime.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + suffix + ".zip";
        Path p = dir.resolve(name).toAbsolutePath();
        jdbc.execute("BACKUP TO '" + p.toString().replace("'", "''") + "'");
        try {
            return new Backup(name, Files.size(p), Instant.now());
        } catch (IOException e) {
            throw new IllegalStateException("Backup file missing", e);
        }
    }

    public List<Backup> list() {
        if (!Files.isDirectory(dir)) return List.of();
        try (var files = Files.list(dir)) {
            return files.filter(p -> NAME.matcher(p.getFileName().toString()).matches())
                    .map(p -> {
                        try {
                            return new Backup(p.getFileName().toString(), Files.size(p), Files.getLastModifiedTime(p).toInstant());
                        } catch (IOException e) {
                            return null;
                        }
                    })
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(Backup::createdAt).reversed())
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    // Only names this service wrote: no path tricks.
    public Path file(String name) {
        if (name == null || !NAME.matcher(name).matches()) throw new IllegalArgumentException("Unknown backup.");
        Path p = dir.resolve(name);
        if (!Files.isRegularFile(p)) throw new IllegalArgumentException("Unknown backup.");
        return p;
    }

    // Saves the current state first, so a restore can itself be undone.
    public Backup scheduleRestore(String name) {
        file(name);
        Backup safety = create("-before-restore");
        try {
            Files.writeString(dir.resolve(PENDING), name);
        } catch (IOException e) {
            throw new IllegalStateException("Could not mark the restore", e);
        }
        LOG.warn("Restore of {} scheduled for the next start (current state saved as {})", name, safety.name());
        return safety;
    }

    public void cancelRestore() {
        try {
            Files.deleteIfExists(dir.resolve(PENDING));
        } catch (IOException e) {
            throw new IllegalStateException("Could not cancel the restore", e);
        }
    }

    public String pendingRestore() {
        try {
            Path p = dir.resolve(PENDING);
            return Files.exists(p) ? Files.readString(p).trim() : null;
        } catch (IOException e) {
            return null;
        }
    }

    // Runs before the database is opened (BackendApplication): replaces the save with the marked backup.
    public static void applyPendingRestore(Environment env) {
        Path dir = dir(env), marker = dir.resolve(PENDING), db = dbFile(env);
        if (!Files.exists(marker) || db == null) return;
        try {
            String name = Files.readString(marker).trim();
            Files.delete(marker); // never loop on a broken backup
            if (!NAME.matcher(name).matches()) return;
            Path tmp = db.resolveSibling(db.getFileName() + ".restoring");
            boolean found = false;
            try (InputStream in = Files.newInputStream(dir.resolve(name)); ZipInputStream zip = new ZipInputStream(in)) {
                for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                    if (e.getName().endsWith(".mv.db")) {
                        Files.copy(zip, tmp, StandardCopyOption.REPLACE_EXISTING);
                        found = true;
                        break;
                    }
                }
            }
            if (!found) {
                LOG.error("Backup {} has no database file; restore skipped", name);
                return;
            }
            Files.createDirectories(db.toAbsolutePath().getParent());
            Files.move(tmp, db, StandardCopyOption.REPLACE_EXISTING);
            // a freshly restored file fails the first app boot once (enum read); opening and closing it here takes that hit
            String base = db.toString().substring(0, db.toString().length() - ".mv.db".length());
            try (var c = DriverManager.getConnection("jdbc:h2:file:" + base, env.getProperty("spring.datasource.username", "sa"),
                    env.getProperty("spring.datasource.password", ""))) {
                c.createStatement().execute("SELECT 1");
            }
            LOG.warn("Restored the save from backup {}", name);
        } catch (Exception e) {
            LOG.error("Restore failed; the current save is unchanged unless noted above", e);
        }
    }
}
