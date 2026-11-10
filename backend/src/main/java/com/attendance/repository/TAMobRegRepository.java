package com.attendance.repository;

import com.attendance.entity.TAMobReg;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TAMobRegRepository extends JpaRepository<TAMobReg, String> {
    Optional<TAMobReg> findByEmpNo(String empNo);
}
