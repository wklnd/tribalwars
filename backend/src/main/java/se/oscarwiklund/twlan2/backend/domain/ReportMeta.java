package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// What a player did with one of their reports: own title, folder, public link, and who forwarded it to them.
@Entity
@Table(name = "report_meta")
public class ReportMeta {

    @Id
    private Long reportId;
    private Long accountId;
    private String title;
    private Long folderId;
    private String publicToken;
    private String forwardedFrom;

    public ReportMeta() {}
    public ReportMeta(Long reportId, Long accountId) { this.reportId = reportId; this.accountId = accountId; }

    public Long getReportId() { return reportId; }
    public Long getAccountId() { return accountId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Long getFolderId() { return folderId; }
    public void setFolderId(Long folderId) { this.folderId = folderId; }
    public String getPublicToken() { return publicToken; }
    public void setPublicToken(String publicToken) { this.publicToken = publicToken; }
    public String getForwardedFrom() { return forwardedFrom; }
    public void setForwardedFrom(String forwardedFrom) { this.forwardedFrom = forwardedFrom; }
}
