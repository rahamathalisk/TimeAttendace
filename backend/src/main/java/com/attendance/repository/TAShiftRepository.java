package com.attendance.repository;

import com.attendance.entity.TAShift;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TAShiftRepository extends JpaRepository<TAShift, Integer> {
    Optional<TAShift> findByEmpNo(String empNo);
    Optional<TAShift> findByEmpSeq(Integer empSeq);
    List<TAShift> findByDeptCodeAndLocation(Integer deptCode, Integer location);
    List<TAShift> findByDeptCode(Integer deptCode);
}
