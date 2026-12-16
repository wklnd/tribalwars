package se.oscarwiklund.twlan2.backend.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import se.oscarwiklund.twlan2.backend.domain.ReportSeen;

import java.util.Optional;

public interface ReportSeenRepository extends JpaRepository<ReportSeen, Long> {
    Optional<ReportSeen> findByAccountIdAndWorldId(Long accountId, Long worldId);
    void deleteByAccountId(Long accountId);
}
