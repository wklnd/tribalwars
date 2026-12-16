package se.oscarwiklund.twlan2.backend.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import se.oscarwiklund.twlan2.backend.domain.ReportFolder;

import java.util.List;

public interface ReportFolderRepository extends JpaRepository<ReportFolder, Long> {
    List<ReportFolder> findByAccountIdAndWorldIdOrderByIdAsc(Long accountId, Long worldId);
}
