package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.MarketOffer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface MarketOfferRepository extends JpaRepository<MarketOffer, Long> {
    List<MarketOffer> findByWorldId(Long worldId);
    List<MarketOffer> findByVillageId(Long villageId);
    List<MarketOffer> findTop50ByExpiresAtBeforeOrderByExpiresAtAsc(Instant now);
    void deleteByVillageId(Long villageId);
}
