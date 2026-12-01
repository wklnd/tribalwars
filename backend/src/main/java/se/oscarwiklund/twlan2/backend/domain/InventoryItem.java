package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.*;

// How many of one item (ItemType name in code, kept as text so new kinds need no enum migration) a player owns in a world.
// fresh = the "New" badge, cleared when the player looks at the item.
@Entity
@Table(name = "inventory_item", uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "worldId", "code"}))
public class InventoryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long accountId;
    private Long worldId;
    private String code;
    private int amount;
    private boolean fresh;

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public Long getWorldId() { return worldId; }
    public void setWorldId(Long worldId) { this.worldId = worldId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public int getAmount() { return amount; }
    public void setAmount(int amount) { this.amount = amount; }
    public boolean isFresh() { return fresh; }
    public void setFresh(boolean fresh) { this.fresh = fresh; }
}
