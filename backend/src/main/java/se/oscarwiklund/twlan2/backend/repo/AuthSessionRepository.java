package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.AuthSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface AuthSessionRepository extends JpaRepository<AuthSession, String> {
    void deleteByAccountId(Long accountId);

    @Modifying
    @Query("update AuthSession s set s.lastUsedAt = :now where s.token = :token")
    int touch(@Param("token") String token, @Param("now") Instant now);

    // Sessions from before lastUsedAt existed start counting now; idle ones are dropped.
    @Modifying
    @Query("update AuthSession s set s.lastUsedAt = :now where s.lastUsedAt is null")
    int startClocks(@Param("now") Instant now);

    @Modifying
    @Query("delete from AuthSession s where s.lastUsedAt < :before")
    int deleteIdleSince(@Param("before") Instant before);
}
