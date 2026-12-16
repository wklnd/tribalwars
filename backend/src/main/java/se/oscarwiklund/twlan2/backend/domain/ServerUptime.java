package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

// One server run: from start until the last heartbeat. The gaps between runs are downtime.
@Entity
@Table(name = "server_uptime")
public class ServerUptime {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Instant startedAt;
    private Instant lastSeenAt;

    public ServerUptime() {}
    public ServerUptime(Instant startedAt) { this.startedAt = startedAt; this.lastSeenAt = startedAt; }

    public static ServerUptime ran(Instant from, Instant to) {
        ServerUptime r = new ServerUptime(from);
        r.lastSeenAt = to;
        return r;
    }

    public Long getId() { return id; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(Instant lastSeenAt) { this.lastSeenAt = lastSeenAt; }
}
