package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.Friendship;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {
    List<Friendship> findByRequesterIdOrTargetId(Long requesterId, Long targetId);
    long countByTargetIdAndAcceptedFalse(Long targetId);
    @org.springframework.data.jpa.repository.Query("select count(f) from Friendship f where f.accepted = true and (f.requesterId = ?1 or f.targetId = ?1)")
    long countFriends(Long accountId);
    Optional<Friendship> findByRequesterIdAndTargetId(Long requesterId, Long targetId);
}
