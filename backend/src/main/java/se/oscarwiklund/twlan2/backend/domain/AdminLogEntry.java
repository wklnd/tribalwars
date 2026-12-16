package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

// One change made through the admin panel (any non-GET /api/admin request): who, when, what.
@Entity
@Table(name = "admin_log")
public class AdminLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Instant at;
    private String adminName;
    private String method;
    @Column(length = 500)
    private String path;
    private int status;

    public AdminLogEntry() {}
    public AdminLogEntry(Instant at, String adminName, String method, String path, int status) {
        this.at = at;
        this.adminName = adminName;
        this.method = method;
        this.path = path.length() > 500 ? path.substring(0, 500) : path;
        this.status = status;
    }

    public Long getId() { return id; }
    public Instant getAt() { return at; }
    public String getAdminName() { return adminName; }
    public String getMethod() { return method; }
    public String getPath() { return path; }
    public int getStatus() { return status; }
}
