package com.attendance.repository;

import com.attendance.entity.TATimeAttendEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;

@Repository
public interface TATimeAttendEntryRepository extends JpaRepository<TATimeAttendEntry, Integer> {

    @Query("SELECT e FROM TATimeAttendEntry e WHERE " +
           "(:empNo IS NULL OR e.empNo = :empNo) AND " +
           "(:type IS NULL OR e.transactionType = :type OR (:type = 'C' AND e.transactionType = 'O')) AND " +
           "(:fromDate IS NULL OR e.transactionDate >= :fromDate) AND " +
           "(:toDate IS NULL OR e.transactionDate <= :toDate) AND " +
           "(e.status = 'A') " +
           "ORDER BY e.transactionDate DESC, e.transactionTime DESC")
    List<TATimeAttendEntry> searchEntries(
            @Param("empNo") String empNo,
            @Param("type") String type,
            @Param("fromDate") Date fromDate,
            @Param("toDate") Date toDate
    );

    List<TATimeAttendEntry> findByEmpNoAndTransactionDate(String empNo, Date date);

    boolean existsByEmpSeqAndTransactionDateAndTransactionTimeAndTransactionTypeAndStatusAndDocNoNot(
            Integer empSeq, Date transactionDate, Date transactionTime, String transactionType, String status, Integer docNo);
}
