package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;

// A player's own report folder (the original's "Ordner"), per world.
@Entity
@Table(name = "report_folder")
public class ReportFolder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long worldId;
    private String name;

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public Long getWorldId() { return worldId; }
    public void setWorldId(Long worldId) { this.worldId = worldId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
