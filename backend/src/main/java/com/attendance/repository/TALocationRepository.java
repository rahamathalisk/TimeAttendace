package com.attendance.repository;

import com.attendance.entity.TALocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TALocationRepository extends JpaRepository<TALocation, Integer> {
    List<TALocation> findByStatus(String status);
    List<TALocation> findByLocDescContainingIgnoreCaseAndStatus(String locDesc, String status);
}
