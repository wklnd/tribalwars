package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;
import java.time.LocalDate;

// A player's 9-day daily login bonus cycle in one world: opened = bit (day-1) per chest already opened.
@Entity
@Table(name = "daily_bonus", uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "worldId"}))
public class DailyBonus {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long accountId;
    private Long worldId;
    private LocalDate cycleStart;
    private int opened;

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public Long getWorldId() { return worldId; }
    public void setWorldId(Long worldId) { this.worldId = worldId; }
    public LocalDate getCycleStart() { return cycleStart; }
    public void setCycleStart(LocalDate cycleStart) { this.cycleStart = cycleStart; }
    public int getOpened() { return opened; }
    public void setOpened(int opened) { this.opened = opened; }
}
