package com.attendance.repository;

import com.attendance.entity.TALeaveApply;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;
import java.util.Optional;

@Repository
public interface TALeaveApplyRepository extends JpaRepository<TALeaveApply, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM TALeaveApply a WHERE a.leaveAppId = :id")
    Optional<TALeaveApply> findForDecision(@Param("id") Integer id);

    List<TALeaveApply> findByEmpNoOrderByFromDateDesc(String empNo);

    List<TALeaveApply> findByApprovalStatusOrderByFromDateDesc(String approvalStatus);

    List<TALeaveApply> findByResumptionStatusOrderByResumptionDateDesc(String resumptionStatus);

    Optional<TALeaveApply> findByDocNo(Integer docNo);

    boolean existsByEmpSeqAndLeaveType_LeaveCodeIgnoreCaseAndStatusAndApprovalStatusIn(
            Integer empSeq, String leaveCode, String status, List<String> approvalStatuses);

    @Query("SELECT MAX(a.docNo) FROM TALeaveApply a")
    Integer findMaxDocNo();

    /** Locks the highest document row so concurrent submissions queue up instead of reusing a number. */
    @Query(value = "SELECT DOCNO FROM ta_leave_apply ORDER BY DOCNO DESC LIMIT 1 FOR UPDATE", nativeQuery = true)
    Integer lockMaxDocNo();

    @Query("SELECT a FROM TALeaveApply a WHERE " +
           "(:empNo IS NULL OR a.empNo = :empNo) AND " +
           "(:status IS NULL OR a.approvalStatus = :status) AND " +
           "(:fromDate IS NULL OR a.fromDate >= :fromDate) AND " +
           "(:toDate IS NULL OR a.toDate <= :toDate) " +
           "ORDER BY a.fromDate DESC")
    List<TALeaveApply> searchLeaveApplications(
            @Param("empNo") String empNo,
            @Param("status") String status,
            @Param("fromDate") Date fromDate,
            @Param("toDate") Date toDate
    );

    @Query("SELECT a FROM TALeaveApply a WHERE " +
           "a.empNo = :empNo AND a.status = 'A' AND a.approvalStatus IN ('APPROVED', 'RESUMED') AND " +
           "a.fromDate <= :endDate AND a.toDate >= :startDate")
    List<TALeaveApply> findApprovedLeavesForPeriod(
            @Param("empNo") String empNo,
            @Param("startDate") Date startDate,
            @Param("endDate") Date endDate
    );

    @Query("SELECT a FROM TALeaveApply a WHERE " +
           "a.status = 'A' AND a.approvalStatus IN ('APPROVED', 'RESUMED') AND " +
           "a.fromDate <= :endDate AND a.toDate >= :startDate")
    List<TALeaveApply> findAllApprovedLeavesForPeriod(
            @Param("startDate") Date startDate,
            @Param("endDate") Date endDate
    );

    // Actual return ends a full-day absence on the preceding date, including early and late returns.
    @Query("""
        SELECT a FROM TALeaveApply a
        WHERE a.empNo = :empNo AND a.status = 'A'
        AND a.approvalStatus IN ('PENDING', 'APPROVED', 'RESUMED') AND a.fromDate <= :toDate
        AND (CASE WHEN a.resumptionStatus = 'APPROVED' AND a.resumptionDate IS NOT NULL
                  THEN CASE WHEN a.resumptionDate > :fromDate AND a.resumptionDate > a.fromDate
                                  OR (a.isHalfDay = 'Y' AND a.resumptionDate = a.toDate AND a.toDate >= :fromDate)
                            THEN 1 ELSE 0 END
                  WHEN a.toDate >= :fromDate THEN 1 ELSE 0 END) = 1
        """)
    List<TALeaveApply> findOverlappingActiveLeaves(
            @Param("empNo") String empNo,
            @Param("fromDate") Date fromDate,
            @Param("toDate") Date toDate
    );
}
