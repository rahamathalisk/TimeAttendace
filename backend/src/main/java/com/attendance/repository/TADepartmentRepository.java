package com.attendance.repository;

import com.attendance.entity.TADepartment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TADepartmentRepository extends JpaRepository<TADepartment, Integer> {
    List<TADepartment> findByStatus(String status);
    List<TADepartment> findByDeptNameContainingIgnoreCaseAndStatus(String deptName, String status);
}
