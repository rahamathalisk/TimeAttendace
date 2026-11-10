package com.attendance.repository;

import com.attendance.entity.TALeaveActionLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TALeaveActionLogRepository extends JpaRepository<TALeaveActionLog, Integer> {
    List<TALeaveActionLog> findByLeaveApply_LeaveAppIdOrderByActionDateAsc(Integer leaveAppId);
}
