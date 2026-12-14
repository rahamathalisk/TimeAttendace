package com.attendance.repository;

import com.attendance.entity.TALeaveAccrualLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;

@Repository
public interface TALeaveAccrualLogRepository extends JpaRepository<TALeaveAccrualLog, Integer> {
    List<TALeaveAccrualLog> findByEmpNoAndLeaveYearOrderByCreDtDescAccrualIdDesc(String empNo, int year);
    List<TALeaveAccrualLog> findByEmpNoOrderByCreDtDesc(String empNo);
    List<TALeaveAccrualLog> findTop100ByOrderByCreDtDesc();

    @Query("SELECT DISTINCT l.empSeq FROM TALeaveAccrualLog l WHERE l.leaveTypeId = :leaveTypeId " +
           "AND l.accrualMonth = :month AND l.accrualType = 'MONTHLY_ACCRUAL'")
    Set<Integer> findEmployeesCreditedForMonth(Integer leaveTypeId, String month);
}

