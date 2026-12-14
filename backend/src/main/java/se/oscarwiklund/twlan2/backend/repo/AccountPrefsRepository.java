package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.AccountPrefs;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountPrefsRepository extends JpaRepository<AccountPrefs, Long> {}
