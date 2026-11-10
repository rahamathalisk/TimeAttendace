package com.attendance.repository;

import com.attendance.entity.TACompany;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TACompanyRepository extends JpaRepository<TACompany, Integer> {
    List<TACompany> findByStatus(String status);
    List<TACompany> findByCompNameContainingIgnoreCaseAndStatus(String compName, String status);
}
