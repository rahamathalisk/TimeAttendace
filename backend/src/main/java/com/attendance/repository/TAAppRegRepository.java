package com.attendance.repository;

import com.attendance.entity.TAAppReg;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TAAppRegRepository extends JpaRepository<TAAppReg, String> {
    Optional<TAAppReg> findByUserId(String userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from TAAppReg account where account.userId = :userId")
    Optional<TAAppReg> lockByUserId(@Param("userId") String userId);
    Optional<TAAppReg> findByEmpNo(String empNo);
}
