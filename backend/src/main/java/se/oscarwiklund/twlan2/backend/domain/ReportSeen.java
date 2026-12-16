package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;

// Newest report id the player has seen the report list with, per world: the menu counts the reports after it.
@Entity
@Table(name = "report_seen", uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "worldId"}))
public class ReportSeen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long worldId;
    private Long seenId;

    public ReportSeen() {}
    public ReportSeen(Long accountId, Long worldId) { this.accountId = accountId; this.worldId = worldId; }

    public Long getSeenId() { return seenId; }
    public void setSeenId(Long seenId) { this.seenId = seenId; }
}
