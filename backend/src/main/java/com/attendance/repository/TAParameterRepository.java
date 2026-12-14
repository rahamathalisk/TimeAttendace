package com.attendance.repository;

import com.attendance.entity.TAParameter;
import com.attendance.entity.TAParameterId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TAParameterRepository extends JpaRepository<TAParameter, TAParameterId> {

    boolean existsByIdCntryCdAndIdRecdId(Integer cntryCd, String recdId);

    List<TAParameter> findByIdCntryCdAndIdRecdIdAndStatusOrderByIdParmCd(
            Integer cntryCd, String recdId, String status);

    @Query("SELECT p FROM TAParameter p WHERE p.id.recdId = :recdId AND p.id.parmCd <> '999' AND p.status = 'A' ORDER BY p.id.parmCd ASC")
    List<TAParameter> findActiveParametersByRecdId(@Param("recdId") String recdId);

    @Query("SELECT p FROM TAParameter p WHERE p.id.recdId = :recdId AND p.status = 'A' ORDER BY p.id.parmCd ASC")
    List<TAParameter> findAllByRecdId(@Param("recdId") String recdId);

    @Query("SELECT p FROM TAParameter p WHERE p.id.parmCd = '999' AND p.status = 'A' ORDER BY p.id.recdId ASC")
    List<TAParameter> findDistinctRecordTypes();

    @Query("SELECT p FROM TAParameter p WHERE p.status = 'A' ORDER BY p.id.recdId ASC, p.id.parmCd ASC")
    List<TAParameter> findAllActiveParameters();

    @Query("SELECT p FROM TAParameter p WHERE (:recdId IS NULL OR p.id.recdId = :recdId) " +
           "ORDER BY p.id.recdId, p.id.parmCd")
    List<TAParameter> findParametersIncludingInactive(String recdId);
}
