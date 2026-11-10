package com.attendance.repository;

import com.attendance.entity.TAEmployee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TAEmployeeRepository extends JpaRepository<TAEmployee, Integer> {
    Optional<TAEmployee> findByEmpNo(String empNo);
    List<TAEmployee> findByStatus(String status);
    List<TAEmployee> findByDeptCodeAndStatus(Integer deptCode, String status);
    List<TAEmployee> findByDeptCodeAndLocCodeAndStatus(Integer deptCode, Integer locCode, String status);

    @Query("SELECT e FROM TAEmployee e WHERE " +
           "(:deptCode IS NULL OR e.deptCode = :deptCode) AND " +
           "(:locCode IS NULL OR e.locCode = :locCode) AND " +
           "(:empNo IS NULL OR e.empNo = :empNo) AND " +
           "(:jrsrInd IS NULL OR e.jrsrInd = :jrsrInd) AND " +
           "(e.status = 'A')")
    List<TAEmployee> searchEmployees(
            @Param("deptCode") Integer deptCode,
            @Param("locCode") Integer locCode,
            @Param("empNo") String empNo,
            @Param("jrsrInd") String jrsrInd
    );
}
