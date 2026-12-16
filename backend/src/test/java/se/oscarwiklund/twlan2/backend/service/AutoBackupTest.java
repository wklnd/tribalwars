package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Automatic backups keep only the newest few, and never touch hand-made ones.
class AutoBackupTest {

    @TempDir Path tmp;

    @Test
    void onlyTheNewestAutomaticBackupsStay() throws Exception {
        String url = "jdbc:h2:file:" + tmp.resolve("db/twlan2");
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(url, "sa", ""));
        jdbc.execute("CREATE TABLE t (x INT)");
        Path dir = tmp.resolve("backups");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("twlan-20200101-000000.zip"), "manual");
        for (int i = 1; i <= 3; i++) {
            Path old = dir.resolve("twlan-2020010" + i + "-000000-auto.zip");
            Files.writeString(old, "old");
            Files.setLastModifiedTime(old, java.nio.file.attribute.FileTime.fromMillis(1_000_000L * i));
        }
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.datasource.url", url)
                .withProperty("game.backup-dir", dir.toString())
                .withProperty("game.auto-backup-keep", "2");
        new BackupService(jdbc, env).autoBackup();

        try (var files = Files.list(dir)) {
            var names = files.map(p -> p.getFileName().toString()).sorted().toList();
            assertEquals(3, names.size(), names.toString()); // the manual one, the new one and the newest old one
            assertEquals("twlan-20200101-000000.zip", names.get(0));
            assertEquals("twlan-20200103-000000-auto.zip", names.get(1));
        }
    }
}
