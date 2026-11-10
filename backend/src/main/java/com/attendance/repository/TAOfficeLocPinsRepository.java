package com.attendance.repository;

import com.attendance.entity.TAOfficeLocPins;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TAOfficeLocPinsRepository extends JpaRepository<TAOfficeLocPins, Integer> {
    List<TAOfficeLocPins> findByDeptNoAndLocationAndStatus(Integer deptNo, Integer location, String status);
    List<TAOfficeLocPins> findByStatus(String status);
}
