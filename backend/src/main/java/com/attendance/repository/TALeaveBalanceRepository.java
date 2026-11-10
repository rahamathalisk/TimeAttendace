package com.attendance.repository;

import com.attendance.entity.TALeaveBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TALeaveBalanceRepository extends JpaRepository<TALeaveBalance, Integer> {
    List<TALeaveBalance> findByEmpNoAndLeaveYearAndStatus(String empNo, Integer leaveYear, String status);
    List<TALeaveBalance> findByEmpSeqAndLeaveYearAndStatus(Integer empSeq, Integer leaveYear, String status);
    Optional<TALeaveBalance> findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(Integer empSeq, Integer leaveTypeId, Integer leaveYear, String status);
}
