package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.NpcHostility;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NpcHostilityRepository extends JpaRepository<NpcHostility, Long> {
    List<NpcHostility> findByWorldId(Long worldId);
    List<NpcHostility> findByAccountId(Long accountId);
    Optional<NpcHostility> findByAccountIdAndEnemyAccountId(Long accountId, Long enemyAccountId);
    void deleteByAccountId(Long accountId);
    void deleteByEnemyAccountId(Long enemyAccountId);
    void deleteByWorldId(Long worldId);
}
