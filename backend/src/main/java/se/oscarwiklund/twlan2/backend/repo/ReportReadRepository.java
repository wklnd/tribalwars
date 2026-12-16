package se.oscarwiklund.twlan2.backend.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.oscarwiklund.twlan2.backend.domain.ReportRead;

import java.util.Collection;
import java.util.List;

public interface ReportReadRepository extends JpaRepository<ReportRead, Long> {
    @Query("select r.reportId from ReportRead r where r.accountId = :account")
    List<Long> idsOf(@Param("account") Long accountId);

    @Modifying
    @Query("delete from ReportRead r where r.reportId in :ids")
    int deleteByReportIds(@Param("ids") Collection<Long> ids);

    @Modifying
    @Query("delete from ReportRead r where r.accountId = :account")
    int deleteByAccount(@Param("account") Long accountId);
}
