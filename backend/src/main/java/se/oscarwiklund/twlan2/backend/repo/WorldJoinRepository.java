package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.WorldJoin;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WorldJoinRepository extends JpaRepository<WorldJoin, Long> {
    Optional<WorldJoin> findByAccountIdAndWorldId(Long accountId, Long worldId);
}
