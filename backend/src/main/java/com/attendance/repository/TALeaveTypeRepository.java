package com.attendance.repository;

import com.attendance.entity.TALeaveType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TALeaveTypeRepository extends JpaRepository<TALeaveType, Integer> {
    List<TALeaveType> findByStatus(String status);
    Optional<TALeaveType> findByLeaveCodeAndStatus(String leaveCode, String status);
}
