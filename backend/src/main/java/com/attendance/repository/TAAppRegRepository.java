package com.attendance.repository;

import com.attendance.entity.TAAppReg;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TAAppRegRepository extends JpaRepository<TAAppReg, String> {
    Optional<TAAppReg> findByUserId(String userId);
    Optional<TAAppReg> findByEmpNo(String empNo);
}
