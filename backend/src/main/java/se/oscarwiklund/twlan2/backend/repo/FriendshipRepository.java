package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.Friendship;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {
    List<Friendship> findByRequesterIdOrTargetId(Long requesterId, Long targetId);
    long countByTargetIdAndAcceptedFalse(Long targetId);
    Optional<Friendship> findByRequesterIdAndTargetId(Long requesterId, Long targetId);
}
