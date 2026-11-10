package com.attendance.repository;

import com.attendance.entity.TATimeAttendData;
import com.attendance.entity.TATimeAttendDataId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;

@Repository
public interface TATimeAttendDataRepository extends JpaRepository<TATimeAttendData, TATimeAttendDataId> {

    @Query("SELECT d FROM TATimeAttendData d WHERE " +
           "(:empNo IS NULL OR d.empNo = :empNo) AND " +
           "(:shop IS NULL OR d.shop = :shop) AND " +
           "(:location IS NULL OR d.location = :location) AND " +
           "(:fromDate IS NULL OR d.id.transactionDate >= :fromDate) AND " +
           "(:toDate IS NULL OR d.id.transactionDate <= :toDate) AND " +
           "(:inOrOut IS NULL OR d.id.transactionType = :inOrOut) " +
           "ORDER BY d.id.transactionTime DESC")
    List<TATimeAttendData> searchPunchedDetails(
            @Param("empNo") String empNo,
            @Param("shop") Integer shop,
            @Param("location") Integer location,
            @Param("fromDate") Date fromDate,
            @Param("toDate") Date toDate,
            @Param("inOrOut") Integer inOrOut
    );

    @Query("SELECT COUNT(d) > 0 FROM TATimeAttendData d WHERE " +
           "d.empNo = :empNo AND d.id.transactionDate = :date AND d.id.transactionType = :type")
    boolean existsPunch(
            @Param("empNo") String empNo,
            @Param("date") Date date,
            @Param("type") Integer type
    );
}
