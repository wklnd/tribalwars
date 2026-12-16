package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.ServerSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServerSettingRepository extends JpaRepository<ServerSetting, String> {
}
