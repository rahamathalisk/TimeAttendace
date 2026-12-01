package com.attendance.repository;

import com.attendance.entity.TADeptLocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TADeptLocationRepository extends JpaRepository<TADeptLocation, Integer> {
    List<TADeptLocation> findByDeptCodeAndStatus(Integer deptCode, String status);
    List<TADeptLocation> findByLocCodeAndStatus(Integer locCode, String status);
    List<TADeptLocation> findByDeptCodeAndLocCodeAndStatus(Integer deptCode, Integer locCode, String status);
    List<TADeptLocation> findByStatus(String status);

    @Query("SELECT m FROM TADeptLocation m WHERE (:deptCode IS NULL OR m.deptCode = :deptCode) " +
           "AND (:locCode IS NULL OR m.locCode = :locCode)")
    List<TADeptLocation> findMappings(Integer deptCode, Integer locCode);
}
