package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.ServerUptime;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServerUptimeRepository extends JpaRepository<ServerUptime, Long> {
}
