package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

// Separate from Tribe so rankings and NPC ticks never load image blobs.
@Entity
@Table(name = "tribe_logo")
public class TribeLogo {
    @Id
    private Long tribeId;
    @Lob
    private byte[] png;

    protected TribeLogo() {}

    public TribeLogo(Long tribeId, byte[] png) {
        this.tribeId = tribeId;
        this.png = png;
    }

    public byte[] getPng() { return png; }
}
