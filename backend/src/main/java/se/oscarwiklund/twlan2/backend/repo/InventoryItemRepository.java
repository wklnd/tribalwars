package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {
    List<InventoryItem> findByAccountIdAndWorldIdOrderById(Long accountId, Long worldId);
    Optional<InventoryItem> findByAccountIdAndWorldIdAndCode(Long accountId, Long worldId, String code);
    long countByAccountIdAndWorldIdAndFreshTrue(Long accountId, Long worldId);
}
