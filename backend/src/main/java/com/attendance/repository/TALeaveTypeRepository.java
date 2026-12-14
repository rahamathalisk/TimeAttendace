package com.attendance.repository;

import com.attendance.entity.TALeaveType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TALeaveTypeRepository extends JpaRepository<TALeaveType, Integer> {
    List<TALeaveType> findByStatus(String status);
    boolean existsByCntryCdAndLeaveCodeIgnoreCase(Integer cntryCd, String leaveCode);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TALeaveType> findFirstByLeaveCodeIgnoreCaseAndStatusOrderByLeaveTypeIdAsc(String leaveCode, String status);
}
