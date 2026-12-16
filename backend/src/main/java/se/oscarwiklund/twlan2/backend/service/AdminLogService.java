package se.oscarwiklund.twlan2.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.oscarwiklund.twlan2.backend.domain.AdminLogEntry;
import se.oscarwiklund.twlan2.backend.repo.AdminLogRepository;

import java.time.Instant;
import java.util.List;

// Written by WebConfig after every non-GET admin request, so no admin endpoint has to remember to log itself.
@Service
public class AdminLogService {

    private static final Logger LOG = LoggerFactory.getLogger(AdminLogService.class);
    private final AdminLogRepository log;

    public AdminLogService(AdminLogRepository log) {
        this.log = log;
    }

    public void record(String adminName, String method, String path, int status) {
        try {
            log.save(new AdminLogEntry(Instant.now(), adminName, method, path, status));
        } catch (RuntimeException e) {
            LOG.warn("Admin action not logged: {} {} by {} ({})", method, path, adminName, e.toString());
        }
    }

    public List<AdminLogEntry> latest() { return log.findTop300ByOrderByIdDesc(); }
}
