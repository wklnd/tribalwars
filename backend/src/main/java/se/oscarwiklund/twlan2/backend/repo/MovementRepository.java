package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.Movement;
import se.oscarwiklund.twlan2.backend.domain.MovementType;
import se.oscarwiklund.twlan2.backend.domain.Village;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface MovementRepository extends JpaRepository<Movement, Long> {
    // in arrival order (ties: the order they were sent), so a clear timed just before its noblemen fights first
    List<Movement> findTop50ByArrivesAtLessThanEqualOrderByArrivesAtAscIdAsc(Instant now);
    List<Movement> findByOriginVillageOrTargetVillage(Village origin, Village target);
    // A village's own troops on the road, summed per unit type: commands it sent out and troops on their way back to it.
    @Query("select key(u), sum(u) from Movement m join m.units u where (m.originVillage = :v and m.type <> :ret)"
            + " or (m.targetVillage = :v and m.type = :ret) group by key(u)")
    List<Object[]> sumUnitsAway(@Param("v") Village village, @Param("ret") MovementType returnType);
    List<Movement> findByOriginVillageAndTargetVillageAndTypeAndDepartedAtAfter(Village origin, Village target, MovementType type, Instant after);
    // Commands of one type a player has on the way to villages of the given owners (a war declared by attacking stands while one is underway).
    @Query("select count(m) from Movement m where m.type = :type and m.originVillage.owner.id = :sender and m.targetVillage.owner.id in :owners")
    long countFromOwnerTo(@Param("sender") Long senderAccountId, @Param("owners") java.util.Collection<Long> ownerIds, @Param("type") MovementType type);
    // Commands of one type on the way to a player's villages from somebody else.
    @Query("select count(m) from Movement m where m.type = :type and m.targetVillage.owner.id = :owner and m.originVillage.owner.id <> :owner")
    long countIncoming(@Param("owner") Long ownerId, @Param("type") MovementType type);
}
