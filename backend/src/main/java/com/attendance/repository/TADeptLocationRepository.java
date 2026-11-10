package com.attendance.repository;

import com.attendance.entity.TADeptLocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TADeptLocationRepository extends JpaRepository<TADeptLocation, Integer> {
    List<TADeptLocation> findByDeptCodeAndStatus(Integer deptCode, String status);
    List<TADeptLocation> findByLocCodeAndStatus(Integer locCode, String status);
    List<TADeptLocation> findByDeptCodeAndLocCodeAndStatus(Integer deptCode, Integer locCode, String status);
    List<TADeptLocation> findByStatus(String status);
}
