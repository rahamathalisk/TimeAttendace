package com.attendance.repository;

import com.attendance.entity.TATimeAttendSummry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;

@Repository
public interface TATimeAttendSummryRepository extends JpaRepository<TATimeAttendSummry, Integer> {

    @Query("SELECT s FROM TATimeAttendSummry s WHERE " +
           "s.empNo = :empNo AND " +
           "s.trntDate BETWEEN :startDate AND :endDate " +
           "ORDER BY s.trntDate ASC")
    List<TATimeAttendSummry> findByEmpNoAndDateRange(
            @Param("empNo") String empNo,
            @Param("startDate") Date startDate,
            @Param("endDate") Date endDate
    );

    @Query("SELECT s FROM TATimeAttendSummry s WHERE s.trntDate = :date")
    List<TATimeAttendSummry> findByTrntDate(@Param("date") Date date);
}
