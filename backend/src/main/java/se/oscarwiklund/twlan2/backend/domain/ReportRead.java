package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// A report its owner has opened (no "(new)" any more), kept on the server so it follows them to other devices.
@Entity
@Table(name = "report_read")
public class ReportRead {

    @Id
    private Long reportId;
    private Long accountId;

    public ReportRead() {}
    public ReportRead(Long reportId, Long accountId) { this.reportId = reportId; this.accountId = accountId; }

    public Long getReportId() { return reportId; }
    public Long getAccountId() { return accountId; }
}
