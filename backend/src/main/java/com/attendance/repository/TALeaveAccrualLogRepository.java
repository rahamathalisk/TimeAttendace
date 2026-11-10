package com.attendance.repository;

import com.attendance.entity.TALeaveAccrualLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TALeaveAccrualLogRepository extends JpaRepository<TALeaveAccrualLog, Integer> {
    List<TALeaveAccrualLog> findByEmpNoOrderByCreDtDesc(String empNo);
    List<TALeaveAccrualLog> findTop100ByOrderByCreDtDesc();
}

