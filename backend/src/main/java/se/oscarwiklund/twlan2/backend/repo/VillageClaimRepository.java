package se.oscarwiklund.twlan2.backend.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import se.oscarwiklund.twlan2.backend.domain.VillageClaim;

import java.util.List;

public interface VillageClaimRepository extends JpaRepository<VillageClaim, Long> {
    List<VillageClaim> findByWorldId(Long worldId);
    List<VillageClaim> findByVillageId(Long villageId);
    List<VillageClaim> findByAccountId(Long accountId);
}
