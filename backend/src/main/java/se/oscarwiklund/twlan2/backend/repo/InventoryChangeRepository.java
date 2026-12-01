package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.InventoryChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryChangeRepository extends JpaRepository<InventoryChange, Long> {
    List<InventoryChange> findTop50ByAccountIdAndWorldIdOrderByIdDesc(Long accountId, Long worldId);
    boolean existsByAccountIdAndWorldId(Long accountId, Long worldId);
}
