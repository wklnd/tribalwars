package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.DailyBonus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DailyBonusRepository extends JpaRepository<DailyBonus, Long> {
    Optional<DailyBonus> findByAccountIdAndWorldId(Long accountId, Long worldId);
}
