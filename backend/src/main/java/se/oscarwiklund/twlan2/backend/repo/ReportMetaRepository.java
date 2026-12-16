package se.oscarwiklund.twlan2.backend.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import se.oscarwiklund.twlan2.backend.domain.ReportMeta;

import java.util.List;
import java.util.Optional;

public interface ReportMetaRepository extends JpaRepository<ReportMeta, Long> {
    List<ReportMeta> findByAccountId(Long accountId);
    List<ReportMeta> findByFolderId(Long folderId);
    Optional<ReportMeta> findByPublicToken(String token);
}
