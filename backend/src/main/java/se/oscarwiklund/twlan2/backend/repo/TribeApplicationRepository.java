package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.TribeApplication;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TribeApplicationRepository extends JpaRepository<TribeApplication, Long> {
    List<TribeApplication> findByTribeIdOrderByCreatedAtDesc(Long tribeId);
    List<TribeApplication> findByWorldId(Long worldId);
    List<TribeApplication> findByWorldIdAndAccountIdOrderByCreatedAtDesc(Long worldId, Long accountId);
    Optional<TribeApplication> findByTribeIdAndAccountId(Long tribeId, Long accountId);
    void deleteByTribeId(Long tribeId);
    void deleteByWorldIdAndAccountId(Long worldId, Long accountId);
    void deleteByWorldId(Long worldId);
    void deleteByAccountId(Long accountId);
}
