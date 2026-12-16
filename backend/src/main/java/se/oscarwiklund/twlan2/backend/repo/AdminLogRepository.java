package se.oscarwiklund.twlan2.backend.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import se.oscarwiklund.twlan2.backend.domain.AdminLogEntry;

import java.util.List;

public interface AdminLogRepository extends JpaRepository<AdminLogEntry, Long> {
    List<AdminLogEntry> findTop300ByOrderByIdDesc();
}
