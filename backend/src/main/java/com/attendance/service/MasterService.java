package com.attendance.service;

import com.attendance.entity.*;
import com.attendance.repository.*;
import static com.attendance.service.ManualAudit.RecordType.*;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@Transactional
public class MasterService {

    private static final String TYPE_HEADER_CODE = "999";

    @Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;

    @Autowired
    private ManualAudit audit;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TACompanyRepository companyRepository;

    @Autowired
    private TADepartmentRepository departmentRepository;

    @Autowired
    private TALocationRepository locationRepository;

    @Autowired
    private TADeptLocationRepository deptLocationRepository;

    @Autowired
    private TAOfficeLocPinsRepository officeLocPinsRepository;

    @Autowired
    private TAParameterRepository parameterRepository;

    @Autowired
    private TAEmployeeRepository employeeRepository;

    @Autowired
    private TAShiftRepository shiftRepository;

    // Companies
    public List<TACompany> getCompanies() {
        return companyRepository.findAll();
    }

    public TACompany saveCompany(TACompany company) {
        var before = audit.before(COMPANY, company.getCompCd());
        if (company.getCntryCd() == null) {
            company.setCntryCd(1);
        }
        if (company.getCreBy() == null || company.getCreBy().trim().isEmpty()) {
            company.setCreBy("admin");
        }
        if (company.getStatus() == null || company.getStatus().trim().isEmpty()) {
            company.setStatus("A");
        }
        if (company.getCreDate() == null) {
            company.setCreDate(new Date());
        }
        company.setUpdDate(new Date());
        company.setUpdBy("admin");
        TACompany saved = companyRepository.save(company);
        audit.saved(COMPANY, before, saved.getCompCd());
        return saved;
    }

    public void deleteCompany(Integer compCd) {
        var before = audit.before(COMPANY, compCd);
        requireUnusedMaster("Company", """
                SELECT EXISTS(SELECT 1 FROM ta_employee WHERE CompCode = ?
                    UNION ALL SELECT 1 FROM ta_app_reg WHERE COMPCD = ?
                    UNION ALL SELECT 1 FROM ta_time_attend_data WHERE COMPCD = ?)
                """, compCd, compCd, compCd);
        companyRepository.deleteById(compCd);
        companyRepository.flush();
        audit.deleted(COMPANY, before, compCd);
    }

    // Departments
    public List<TADepartment> getDepartments() {
        return departmentRepository.findByStatus("A");
    }

    public TADepartment saveDepartment(TADepartment department) {
        var before = audit.before(DEPARTMENT, department.getDeptCode());
        if (department.getCntryCd() == null) {
            department.setCntryCd(1);
        }
        if (department.getStatus() == null || department.getStatus().trim().isEmpty()) {
            department.setStatus("A");
        }
        if (department.getCreBy() == null || department.getCreBy().trim().isEmpty()) {
            department.setCreBy("admin");
        }
        if (department.getCreDate() == null) {
            department.setCreDate(new Date());
        }
        department.setUpdDate(new Date());
        department.setUpdBy("admin");
        TADepartment saved = departmentRepository.save(department);
        audit.saved(DEPARTMENT, before, saved.getDeptCode());
        return saved;
    }

    public void deleteDepartment(Integer deptCode) {
        var before = audit.before(DEPARTMENT, deptCode);
        requireUnusedMaster("Department", """
                SELECT EXISTS(SELECT 1 FROM ta_employee WHERE DeptCode = ?
                    UNION ALL SELECT 1 FROM ta_deptlocation WHERE DeptCode = ?
                    UNION ALL SELECT 1 FROM ta_office_loc_pins WHERE DEPTNO = ?
                    UNION ALL SELECT 1 FROM ta_shift WHERE DeptCode = ?
                    UNION ALL SELECT 1 FROM ta_shift_log WHERE DeptCode = ?
                    UNION ALL SELECT 1 FROM ta_time_attend_data WHERE DeptCode = ?)
                """, deptCode, deptCode, deptCode, deptCode, deptCode, deptCode);
        departmentRepository.deleteById(deptCode);
        departmentRepository.flush();
        audit.deleted(DEPARTMENT, before, deptCode);
    }

    // Locations
    public List<TALocation> getLocations() {
        return locationRepository.findAll();
    }

    public TALocation saveLocation(TALocation location) {
        var before = audit.before(LOCATION, location.getLocCode());
        if (location.getCntryCd() == null) {
            location.setCntryCd(1);
        }
        if (location.getStatus() == null || location.getStatus().trim().isEmpty()) {
            location.setStatus("A");
        }
        if (location.getCreBy() == null || location.getCreBy().trim().isEmpty()) {
            location.setCreBy("admin");
        }
        if (location.getCreDate() == null) {
            location.setCreDate(new Date());
        }
        location.setUpdDate(new Date());
        location.setUpdBy("admin");
        TALocation saved = locationRepository.save(location);
        audit.saved(LOCATION, before, saved.getLocCode());
        return saved;
    }

    public void deleteLocation(Integer locCode) {
        var before = audit.before(LOCATION, locCode);
        requireUnusedMaster("Location", """
                SELECT EXISTS(SELECT 1 FROM ta_employee WHERE LocCode = ?
                    UNION ALL SELECT 1 FROM ta_deptlocation WHERE LocCode = ?
                    UNION ALL SELECT 1 FROM ta_office_loc_pins WHERE LOCATION = ?
                    UNION ALL SELECT 1 FROM ta_shift WHERE location = ?
                    UNION ALL SELECT 1 FROM ta_shift_log WHERE location = ?
                    UNION ALL SELECT 1 FROM ta_time_attend_data WHERE LocCode = ? OR LOCATION = ?)
                """, locCode, locCode, locCode, locCode, locCode, locCode, locCode);
        locationRepository.deleteById(locCode);
        locationRepository.flush();
        audit.deleted(LOCATION, before, locCode);
    }

    private void requireUnusedMaster(String type, String sql, Object... keys) {
        if (legacyReadOnly && Boolean.TRUE.equals(jdbcTemplate.queryForObject(sql, Boolean.class, keys))) {
            throw new IllegalArgumentException(type + " is referenced by existing records.");
        }
    }

    // Dept-Locations
    public List<TADeptLocation> getDeptLocations(Integer deptCode, Integer locCode, boolean includeInactive) {
        List<TADeptLocation> list;
        if (includeInactive) {
            list = deptLocationRepository.findMappings(deptCode, locCode);
        } else if (deptCode != null && locCode != null) {
            list = deptLocationRepository.findByDeptCodeAndLocCodeAndStatus(deptCode, locCode, "A");
        } else if (deptCode != null) {
            list = deptLocationRepository.findByDeptCodeAndStatus(deptCode, "A");
        } else if (locCode != null) {
            list = deptLocationRepository.findByLocCodeAndStatus(locCode, "A");
        } else {
            list = deptLocationRepository.findByStatus("A");
        }
        enrichDeptLocations(list);
        return list;
    }

    private void enrichDeptLocations(List<TADeptLocation> list) {
        if (list == null || list.isEmpty()) return;
        Map<Integer, String> deptMap = new HashMap<>();
        departmentRepository.findAll().forEach(d -> deptMap.put(d.getDeptCode(), d.getDeptName()));

        Map<Integer, String> locMap = new HashMap<>();
        locationRepository.findAll().forEach(l -> locMap.put(l.getLocCode(), l.getLocDesc()));

        for (TADeptLocation dl : list) {
            if (dl.getDeptCode() != null) {
                dl.setDeptName(deptMap.getOrDefault(dl.getDeptCode(), "Dept #" + dl.getDeptCode()));
            }
            if (dl.getLocCode() != null) {
                dl.setLocName(locMap.getOrDefault(dl.getLocCode(), "Location #" + dl.getLocCode()));
            }
        }
    }

    public TADeptLocation saveDeptLocation(TADeptLocation deptLocation) {
        var before = audit.before(DEPARTMENT_LOCATION, deptLocation.getDeptLocSeq());
        if (deptLocation.getDeptCode() == null || deptLocation.getLocCode() == null) {
            throw new IllegalArgumentException("Both Department and Location are required");
        }
        List<TADeptLocation> existing = deptLocationRepository.findByDeptCodeAndLocCodeAndStatus(
                deptLocation.getDeptCode(), deptLocation.getLocCode(), "A");
        boolean active = deptLocation.getStatus() == null || deptLocation.getStatus().isBlank() ||
                "A".equalsIgnoreCase(deptLocation.getStatus());
        if (active && existing.stream().anyMatch(mapping ->
                !Objects.equals(mapping.getDeptLocSeq(), deptLocation.getDeptLocSeq()))) {
            throw new IllegalArgumentException("Department and Location mapping already exists");
        }
        if (deptLocation.getCntryCd() == null) {
            deptLocation.setCntryCd(1);
        }
        if (deptLocation.getStatus() == null || deptLocation.getStatus().trim().isEmpty()) {
            deptLocation.setStatus("A");
        }
        if (deptLocation.getCreBy() == null || deptLocation.getCreBy().trim().isEmpty()) {
            deptLocation.setCreBy("admin");
        }
        if (deptLocation.getCreDate() == null) {
            deptLocation.setCreDate(new Date());
        }
        deptLocation.setUpdDate(new Date());
        deptLocation.setUpdBy("admin");
        TADeptLocation saved = deptLocationRepository.save(deptLocation);
        audit.saved(DEPARTMENT_LOCATION, before, saved.getDeptLocSeq());
        enrichDeptLocations(Collections.singletonList(saved));
        return saved;
    }

    public void deleteDeptLocation(Integer deptLocSeq) {
        var before = audit.before(DEPARTMENT_LOCATION, deptLocSeq);
        deptLocationRepository.deleteById(deptLocSeq);
        deptLocationRepository.flush();
        audit.deleted(DEPARTMENT_LOCATION, before, deptLocSeq);
    }

    // Geo Pins
    public List<TAOfficeLocPins> getOfficeLocPins(Integer deptNo, Integer location) {
        List<TAOfficeLocPins> pins;
        if (deptNo != null && location != null) {
            pins = officeLocPinsRepository.findByDeptNoAndLocationAndStatus(deptNo, location, "A");
        } else {
            pins = officeLocPinsRepository.findAll();
        }
        enrichPins(pins);
        return pins;
    }

    private void enrichPins(List<TAOfficeLocPins> pins) {
        if (pins == null || pins.isEmpty()) return;
        Map<Integer, String> deptMap = new HashMap<>();
        departmentRepository.findAll().forEach(d -> deptMap.put(d.getDeptCode(), d.getDeptName()));

        Map<Integer, String> locMap = new HashMap<>();
        locationRepository.findAll().forEach(l -> locMap.put(l.getLocCode(), l.getLocDesc()));

        for (TAOfficeLocPins p : pins) {
            if (p.getDeptNo() != null) {
                p.setDeptName(deptMap.get(p.getDeptNo()));
            }
            if (p.getLocation() != null) {
                p.setLocName(locMap.get(p.getLocation()));
            }
        }
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public TAOfficeLocPins saveOfficeLocPin(TAOfficeLocPins pin) {
        var before = audit.before(GPS_PIN, pin.getId());
        if (pin.getCntryCd() == null) {
            pin.setCntryCd(1);
        }
        if (pin.getGate() == null) {
            pin.setGate(1);
        }
        if (pin.getStatus() == null || pin.getStatus().trim().isEmpty()) {
            pin.setStatus("A");
        }
        if (pin.getCreBy() == null || pin.getCreBy().trim().isEmpty()) {
            pin.setCreBy("admin");
        }
        if (pin.getCreDate() == null) {
            pin.setCreDate(new Date());
        }
        pin.setUpdDate(new Date());
        pin.setUpdBy("admin");
        TAOfficeLocPins saved;
        if (legacyReadOnly && pin.getId() == null) {
            // The shared table has no generated ID. A locking read serializes allocation with inserts.
            var ids = jdbcTemplate.queryForList(
                    "SELECT ID FROM ta_office_loc_pins ORDER BY ID DESC LIMIT 1 FOR UPDATE", Integer.class);
            pin.setId(ids.isEmpty() ? 1 : Math.addExact(ids.getFirst(), 1));
            jdbcTemplate.update("""
                    INSERT INTO ta_office_loc_pins
                        (ID, DEPTNO, GATE, LATITUDE, LONGITUDE, RADIUS, STATUS, LOCATION,
                         CREDATE, CREBY, UPDDATE, UPDBY, CNTRYCD)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, pin.getId(), pin.getDeptNo(), pin.getGate(), pin.getLatitude(), pin.getLongitude(),
                    pin.getRadius(), pin.getStatus(), pin.getLocation(), pin.getCreDate(), pin.getCreBy(),
                    pin.getUpdDate(), pin.getUpdBy(), pin.getCntryCd());
            saved = pin;
        } else {
            saved = officeLocPinsRepository.save(pin);
        }
        audit.saved(GPS_PIN, before, saved.getId());
        enrichPins(Collections.singletonList(saved));
        return saved;
    }

    public void deleteOfficeLocPin(Integer id) {
        var before = audit.before(GPS_PIN, id);
        officeLocPinsRepository.deleteById(id);
        officeLocPinsRepository.flush();
        audit.deleted(GPS_PIN, before, id);
    }

    // Parameters
    public List<TAParameter> getAllParameters() {
        return parameterRepository.findAllActiveParameters();
    }

    public List<TAParameter> getParametersIncludingInactive(String recdId) {
        return parameterRepository.findParametersIncludingInactive(recdId);
    }

    public List<TAParameter> getParametersByRecdId(String recdId) {
        return parameterRepository.findActiveParametersByRecdId(recdId);
    }

    public List<TAParameter> getRecordTypes() {
        return parameterRepository.findDistinctRecordTypes();
    }

    public List<TAParameter> getShiftGroups() {
        List<TAParameter> list = parameterRepository.findActiveParametersByRecdId("SGRP");
        List<TAParameter> filtered = new ArrayList<>();
        for (TAParameter p : list) {
            if (!"999".equals(p.getParmCd())) {
                filtered.add(p);
            }
        }
        return filtered;
    }

    public TAParameter saveParameter(TAParameter param) {
        String recdId = param.getRecdId();
        String parmCd = param.getParmCd();
        if (param.getId() != null) {
            if (recdId == null) recdId = param.getId().getRecdId();
            if (parmCd == null) parmCd = param.getId().getParmCd();
        }
        if (recdId == null || recdId.trim().isEmpty()) {
            throw new IllegalArgumentException("Record ID (Type) is required");
        }
        if (parmCd == null || parmCd.trim().isEmpty()) {
            throw new IllegalArgumentException("Parameter Code is required");
        }
        recdId = recdId.trim().toUpperCase();
        parmCd = parmCd.trim();
        if (recdId.length() > 4) {
            throw new IllegalArgumentException("Record ID cannot exceed 4 characters (e.g., SGRP, RADS, ERRE)");
        }
        if (parmCd.length() > 3) {
            throw new IllegalArgumentException("Parameter Code cannot exceed 3 characters (e.g., 1, 2, 999)");
        }
        if (param.getStatus() == null || param.getStatus().isBlank()) {
            param.setStatus("A");
        }

        return writeParameter(param, new TAParameterId(1, recdId, parmCd), false);
    }

    public TAParameter saveParameterType(String code, String name, boolean create) {
        String recdId = code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
        String description = name == null ? "" : name.strip();
        if (recdId.isEmpty() || recdId.length() > 4 || (create && !recdId.matches("[A-Z0-9]{1,4}"))) {
            throw new IllegalArgumentException("Enter a record type code with 1 to 4 letters or digits.");
        }
        if (description.isEmpty() || description.length() > 250) {
            throw new IllegalArgumentException("Enter a parameter type name up to 250 characters.");
        }
        // Legacy category descriptions are stored as parameter 999 for the record type.
        var id = new TAParameterId(1, recdId, TYPE_HEADER_CODE);
        var existing = parameterRepository.findById(id);
        boolean exists = existing.isPresent() || parameterRepository.existsByIdCntryCdAndIdRecdId(1, recdId);
        if (create && exists) {
            throw new IllegalArgumentException("This record type already exists. Edit it from the list.");
        }
        if (!create && !exists) {
            throw new IllegalArgumentException("This record type no longer exists.");
        }

        TAParameter header = existing.orElseGet(TAParameter::new);
        header.setLngDesc(description);
        return writeParameter(header, id, existing.isEmpty());
    }

    private TAParameter writeParameter(TAParameter param, TAParameterId id, boolean insertOnly) {
        var before = audit.before(PARAMETER, id.getCntryCd(), id.getRecdId(), id.getParmCd());
        if (param.getId() == null || !param.getId().equals(id)) param.setId(id);
        if (param.getCreBy() == null || param.getCreBy().trim().isEmpty()) {
            param.setCreBy("admin");
        }
        if (param.getCreDt() == null) {
            param.setCreDt(new Date());
        }
        param.setUpdDt(new Date());
        param.setUpdBy("admin");
        TAParameter saved;
        if (insertOnly) {
            entityManager.persist(param);
            saved = param;
        } else {
            saved = parameterRepository.save(param);
        }
        audit.saved(PARAMETER, before, id.getCntryCd(), id.getRecdId(), id.getParmCd());
        return saved;
    }

    public void deleteParameter(String recdId, String parmCd) {
        var before = audit.before(PARAMETER, 1, recdId, parmCd);
        if (TYPE_HEADER_CODE.equals(parmCd) && Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ta_paramtr WHERE CNTRYCD = 1 AND RECDID = ? AND PARMCD <> ?)
                """, Boolean.class, recdId, TYPE_HEADER_CODE))) {
            throw new IllegalArgumentException("Remove the entries from this parameter type before deleting it.");
        }
        switch (recdId.toUpperCase(Locale.ROOT)) {
            case "DESG" -> requireUnusedMaster("Designation",
                    "SELECT EXISTS(SELECT 1 FROM ta_employee WHERE DesigCode = ?)", parmCd);
            case "NAT" -> requireUnusedMaster("Nationality",
                    "SELECT EXISTS(SELECT 1 FROM ta_employee WHERE Nationality = ?)", parmCd);
            case "SGRP" -> requireUnusedMaster("Shift group", """
                    SELECT EXISTS(SELECT 1 FROM ta_shift WHERE CAST(ShiftGrp AS CHAR) = ?
                        UNION ALL SELECT 1 FROM ta_shift_log WHERE CAST(ShiftGrp AS CHAR) = ?)
                    """, parmCd, parmCd);
            default -> { }
        }
        parameterRepository.deleteById(new TAParameterId(1, recdId, parmCd));
        parameterRepository.flush();
        audit.deleted(PARAMETER, before, 1, recdId, parmCd);
    }

    // Employees
    public List<TAEmployee> getEmployees(Integer deptCode, Integer locCode, String empNo, String jrsrInd) {
        List<TAEmployee> list;
        if (deptCode == null && locCode == null && (empNo == null || empNo.trim().isEmpty()) && (jrsrInd == null || jrsrInd.trim().isEmpty())) {
            list = employeeRepository.findAll();
        } else {
            list = employeeRepository.searchEmployees(deptCode, locCode,
                    (empNo != null && !empNo.trim().isEmpty()) ? empNo.trim() : null,
                    (jrsrInd != null && !jrsrInd.trim().isEmpty()) ? jrsrInd.trim() : null);
        }
        enrichEmployees(list);
        return list;
    }

    private void enrichEmployees(List<TAEmployee> list) {
        if (list == null || list.isEmpty()) return;
        Map<Integer, String> deptMap = new HashMap<>();
        departmentRepository.findAll().forEach(d -> deptMap.put(d.getDeptCode(), d.getDeptName()));

        Map<Integer, String> locMap = new HashMap<>();
        locationRepository.findAll().forEach(l -> locMap.put(l.getLocCode(), l.getLocDesc()));

        Map<String, Integer> empShiftGrpMap = new HashMap<>();
        shiftRepository.findAll().forEach(s -> {
            if (s.getEmpNo() != null && s.getShiftGrp() != null) {
                empShiftGrpMap.put(s.getEmpNo(), s.getShiftGrp());
            }
        });

        for (TAEmployee e : list) {
            if (e.getDeptCode() != null) {
                e.setDeptName(deptMap.get(e.getDeptCode()));
            }
            if (e.getLocCode() != null) {
                e.setLocName(locMap.get(e.getLocCode()));
            }
            if (e.getShiftGrp() == null && e.getEmpNo() != null) {
                e.setShiftGrp(empShiftGrpMap.get(e.getEmpNo()));
            }
        }
    }

    public Optional<TAEmployee> getEmployeeByEmpNo(String empNo) {
        Optional<TAEmployee> opt = employeeRepository.findByEmpNo(empNo);
        opt.ifPresent(e -> enrichEmployees(Collections.singletonList(e)));
        return opt;
    }

    public TAEmployee saveEmployee(TAEmployee employee) {
        if (employee.getEmpNo() == null || employee.getEmpNo().trim().isEmpty()) {
            throw new IllegalArgumentException("Employee Number is required");
        }
        employee.setEmpNo(employee.getEmpNo().trim());

        var before = audit.before(EMPLOYEE, employee.getEmpNo());

        // If empSeq is null, check if an employee with this empNo already exists to update it cleanly
        Optional<TAEmployee> existingOpt = employeeRepository.findByEmpNo(employee.getEmpNo());
        if (legacyReadOnly && employee.getEmpSeq() == null && existingOpt.isPresent()) {
            throw new IllegalArgumentException("This employee number already exists. Open the employee to edit it.");
        }
        if (legacyReadOnly && employee.getEmpSeq() != null) {
            var existing = existingOpt.filter(record -> employee.getEmpSeq().equals(record.getEmpSeq()))
                    .orElseThrow(() -> new IllegalArgumentException("The employee record no longer matches. Reload the list."));
            employee.setEmpNo(existing.getEmpNo());
            employee.setCntryCd(existing.getCntryCd());
            employee.setCreBy(existing.getCreBy());
            employee.setCreDate(existing.getCreDate());
            employee.setCreIp(existing.getCreIp());
            employee.setCreProg(existing.getCreProg());
        }
        if (existingOpt.isPresent() && employee.getEmpSeq() == null) {
            employee.setEmpSeq(existingOpt.get().getEmpSeq());
            if (employee.getPhoto() == null && existingOpt.get().getPhoto() != null) {
                employee.setPhoto(existingOpt.get().getPhoto());
            }
        } else if (existingOpt.isPresent() && employee.getPhoto() == null && existingOpt.get().getPhoto() != null) {
            employee.setPhoto(existingOpt.get().getPhoto());
        }
        if (employee.getPhoto() != null) {
            if (employee.getPhoto().length == 0) {
                employee.setPhoto(null);
            } else if (employee.getPhoto().length > 65_535) {
                throw new IllegalArgumentException("Photo size must not exceed 65,535 bytes.");
            }
        }

        if (employee.getCntryCd() == null) {
            employee.setCntryCd(1);
        }
        if (employee.getCompCode() == null) {
            employee.setCompCode(1);
        }
        if (employee.getStatus() == null || employee.getStatus().trim().isEmpty()) {
            employee.setStatus("A");
        }
        if (employee.getCreDate() == null) {
            employee.setCreDate(new Date());
        }
        if (employee.getCreBy() == null || employee.getCreBy().trim().isEmpty()) {
            employee.setCreBy("admin");
        }
        employee.setUpdDate(new Date());
        employee.setUpdBy("admin");

        Integer requestedShiftGrp = employee.getShiftGrp();
        TAEmployee saved = employeeRepository.save(employee);
        audit.saved(EMPLOYEE, before, saved.getEmpNo());

        // Ensure Default Shift or requested Shift Group in ta_shift (Legacy AttendanceMasterBean.saveDefaultShift)
        Optional<TAShift> shiftOpt = shiftRepository.findByEmpNo(saved.getEmpNo());
        if (shiftOpt.isEmpty() && (!legacyReadOnly || existingOpt.isEmpty() || requestedShiftGrp != null)) {
            TAShift defaultShift = new TAShift();
            defaultShift.setEmpNo(saved.getEmpNo());
            defaultShift.setEmpSeq(saved.getEmpSeq());
            defaultShift.setDeptCode(saved.getDeptCode() != null ? saved.getDeptCode() : 1);
            defaultShift.setLocation(saved.getLocCode() != null ? saved.getLocCode() : 1);
            defaultShift.setShiftGrp(requestedShiftGrp != null ? requestedShiftGrp : 1);
            saveShift(defaultShift);
        } else if (shiftOpt.isPresent() && requestedShiftGrp != null && !requestedShiftGrp.equals(shiftOpt.get().getShiftGrp())) {
            TAShift existingShift = shiftOpt.get();
            var priorShift = audit.before(SHIFT, existingShift.getShiftId());
            existingShift.setShiftGrp(requestedShiftGrp);
            existingShift.setDeptCode(saved.getDeptCode() != null ? saved.getDeptCode() : existingShift.getDeptCode());
            existingShift.setLocation(saved.getLocCode() != null ? saved.getLocCode() : existingShift.getLocation());
            applyShiftGroupTimes(existingShift, requestedShiftGrp);
            saveShift(existingShift, priorShift);
        }

        enrichEmployees(Collections.singletonList(saved));
        return saved;
    }

    public void deleteEmployee(String empNo) {
        var before = audit.before(EMPLOYEE, empNo);
        var employee = employeeRepository.findByEmpNo(empNo)
                .orElseThrow(() -> new IllegalArgumentException("Employee " + empNo + " was not found."));
        if (legacyReadOnly) {
            if (!"D".equalsIgnoreCase(employee.getStatus()) || employee.getTerminateDate() == null) {
                employee.setStatus("D");
                if (employee.getTerminateDate() == null) employee.setTerminateDate(new Date());
                employee.setUpdDate(new Date());
                audit.savedWithReason(EMPLOYEE, before, "Deactivated to retain attendance history.", empNo);
            }
            return;
        }
        employeeRepository.delete(employee);
        employeeRepository.flush();
        audit.deleted(EMPLOYEE, before, empNo);
    }

    // Designations (from tav_desig)
    public List<Map<String, String>> getDesignations() {
        try {
            List<Object[]> rows = entityManager.createNativeQuery("SELECT DesgCode, DesgDesc, ArDesgDesc FROM tav_desig ORDER BY DesgCode ASC").getResultList();
            List<Map<String, String>> list = new ArrayList<>();
            for (Object[] r : rows) {
                Map<String, String> m = new HashMap<>();
                m.put("desgCode", r[0] != null ? r[0].toString() : "");
                m.put("desgDesc", r[1] != null ? r[1].toString() : "");
                m.put("arDesgDesc", r[2] != null ? r[2].toString() : "");
                list.add(m);
            }
            return list;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    // Nationalities (from tav_nationality)
    public List<Map<String, String>> getNationalities() {
        try {
            List<Object[]> rows = entityManager.createNativeQuery("SELECT NatCode, NatDesc, ArNatDesc FROM tav_nationality ORDER BY NatCode ASC").getResultList();
            List<Map<String, String>> list = new ArrayList<>();
            for (Object[] r : rows) {
                Map<String, String> m = new HashMap<>();
                m.put("natCode", r[0] != null ? r[0].toString() : "");
                m.put("natDesc", r[1] != null ? r[1].toString() : "");
                m.put("arNatDesc", r[2] != null ? r[2].toString() : "");
                list.add(m);
            }
            return list;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    // Shifts
    public List<TAShift> getShifts(Integer deptCode, Integer location) {
        List<TAShift> shifts;
        if (deptCode != null && location != null) {
            shifts = shiftRepository.findByDeptCodeAndLocation(deptCode, location);
        } else if (deptCode != null) {
            shifts = shiftRepository.findByDeptCode(deptCode);
        } else {
            shifts = shiftRepository.findAll();
        }
        enrichShifts(shifts);
        return shifts;
    }

    private void enrichShifts(List<TAShift> shifts) {
        if (shifts == null || shifts.isEmpty()) return;
        Map<String, String> empMap = new HashMap<>();
        employeeRepository.findAll().forEach(e -> empMap.put(e.getEmpNo(), e.getEmpName()));

        Map<Integer, String> deptMap = new HashMap<>();
        departmentRepository.findAll().forEach(d -> deptMap.put(d.getDeptCode(), d.getDeptName()));

        Map<Integer, String> locMap = new HashMap<>();
        locationRepository.findAll().forEach(l -> locMap.put(l.getLocCode(), l.getLocDesc()));

        Map<String, String> sgrpMap = new HashMap<>();
        parameterRepository.findActiveParametersByRecdId("SGRP").forEach(p -> sgrpMap.put(p.getParmCd(), p.getLngDesc()));

        for (TAShift s : shifts) {
            if (s.getEmpNo() != null) {
                s.setEmpName(empMap.get(s.getEmpNo()));
            }
            if (s.getDeptCode() != null) {
                s.setDeptName(deptMap.get(s.getDeptCode()));
            }
            if (s.getLocation() != null) {
                s.setLocName(locMap.get(s.getLocation()));
            }
            if (s.getShiftGrp() != null) {
                s.setShiftGrpDesc(sgrpMap.get(String.valueOf(s.getShiftGrp())));
            }
        }
    }

    public Optional<TAShift> getShiftByEmpNo(String empNo) {
        Optional<TAShift> shift = shiftRepository.findByEmpNo(empNo);
        shift.ifPresent(s -> enrichShifts(Collections.singletonList(s)));
        return shift;
    }

    private void applyShiftGroupTimes(TAShift shift, Integer shiftGrp) {
        if (shiftGrp == null) return;
        Optional<TAParameter> paramOpt = parameterRepository.findById(new TAParameterId(1, "SGRP", String.valueOf(shiftGrp)));
        if (paramOpt.isPresent()) {
            TAParameter p = paramOpt.get();
            if (p.getDate1() != null) shift.setShift1From(p.getDate1());
            if (p.getDate2() != null) shift.setShift1To(p.getDate2());
            shift.setShift2From(p.getDate3());
            shift.setShift2To(p.getDate4());
            shift.setShiftCode2((p.getDate3() != null && p.getDate4() != null) ? 2 : null);
        }
    }

    public TAShift saveShift(TAShift shift) {
        return saveShift(shift, null);
    }

    private TAShift saveShift(TAShift shift, Map<String, Object> priorShift) {
        if (shift.getEmpNo() == null || shift.getEmpNo().trim().isEmpty()) {
            throw new IllegalArgumentException("Employee Number is required for shift assignment");
        }
        shift.setEmpNo(shift.getEmpNo().trim());

        // If employee already has a shift and shiftId wasn't passed, update their existing shift record
        if (shift.getShiftId() == null) {
            shiftRepository.findByEmpNo(shift.getEmpNo()).ifPresent(existing -> shift.setShiftId(existing.getShiftId()));
        }

        if (shift.getCntryCd() == null) {
            shift.setCntryCd(1);
        }

        Optional<TAEmployee> empOpt = employeeRepository.findByEmpNo(shift.getEmpNo());
        if (empOpt.isPresent()) {
            TAEmployee emp = empOpt.get();
            if (shift.getEmpSeq() == null) shift.setEmpSeq(emp.getEmpSeq());
            if (emp.getDeptCode() != null) shift.setDeptCode(emp.getDeptCode());
            if (emp.getLocCode() != null) shift.setLocation(emp.getLocCode());
        }
        if (shift.getEmpSeq() == null) {
            shift.setEmpSeq(1);
        }
        if (shift.getShiftCode1() == null) {
            shift.setShiftCode1(1);
        }
        if (shift.getShiftGrp() == null) {
            shift.setShiftGrp(1);
        }

        // If shift1From / shift1To not explicitly set, populate from SGRP parameter or default 07:30-16:30
        if (shift.getShift1From() == null || shift.getShift1To() == null) {
            applyShiftGroupTimes(shift, shift.getShiftGrp());
            if (shift.getShift1From() == null) shift.setShift1FromStr("07:30");
            if (shift.getShift1To() == null) shift.setShift1ToStr("16:30");
        }

        if (shift.getShift2From() != null && shift.getShift2To() != null) {
            shift.setShiftCode2(2);
        } else if (shift.getShift2From() == null && shift.getShift2To() == null) {
            shift.setShiftCode2(null);
        }

        // Calculate total work hours
        long totalMs = 0;
        if (shift.getShift1From() != null && shift.getShift1To() != null && shift.getShift1To().after(shift.getShift1From())) {
            totalMs += (shift.getShift1To().getTime() - shift.getShift1From().getTime());
        }
        if (shift.getShift2From() != null && shift.getShift2To() != null && shift.getShift2To().after(shift.getShift2From())) {
            totalMs += (shift.getShift2To().getTime() - shift.getShift2From().getTime());
        }
        if (totalMs > 0) {
            BigDecimal hrs = BigDecimal.valueOf(totalMs / (1000.0 * 60.0 * 60.0)).setScale(2, RoundingMode.HALF_UP);
            shift.setWorkHours(hrs);
        } else if (shift.getWorkHours() == null) {
            shift.setWorkHours(BigDecimal.valueOf(8));
        }

        if (legacyReadOnly) {
            BigDecimal legacyHours = shift.getWorkHours().setScale(1, RoundingMode.HALF_UP);
            if (legacyHours.compareTo(new BigDecimal("9.9")) > 0) {
                throw new IllegalArgumentException("The shared shift table supports up to 9.9 work hours.");
            }
            shift.setWorkHours(legacyHours);
        }

        if (shift.getGraceInTime() == null) {
            shift.setGraceInTime(60);
        }
        if (shift.getGraceOutTime() == null) {
            shift.setGraceOutTime(60);
        }
        if (shift.getCreBy() == null || shift.getCreBy().trim().isEmpty()) {
            shift.setCreBy("admin");
        }
        if (shift.getCreDate() == null) {
            shift.setCreDate(new Date());
        }
        if (shift.getEffectiveFrom() == null) {
            shift.setEffectiveFrom(new Date());
        }
        shift.setUpdDate(new Date());
        shift.setUpdBy("admin");
        var before = priorShift != null ? priorShift : audit.before(SHIFT, shift.getShiftId());
        TAShift saved = shiftRepository.save(shift);
        audit.saved(SHIFT, before, saved.getShiftId());

        // Save Audit Log in ta_shift_log (Legacy AttendanceMasterBean.saveShiftLog)
        try {
            jdbcTemplate.update(
                "INSERT INTO ta_shift_log (ShiftId, CNTRYCD, DeptCode, LOCATION, EMPNO, EMPSEQ, ShiftCode1, shift1from, shift1To, ShiftCode2, shift2from, shift2To, graceInTime, GraceOutTime, CREBY, CREDATE, Creprogid, EffectiveFrom, ShiftGrp, WorkHours) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                saved.getShiftId(), saved.getCntryCd(), saved.getDeptCode(), saved.getLocation(),
                saved.getEmpNo(), saved.getEmpSeq(), saved.getShiftCode1(), saved.getShift1From(), saved.getShift1To(),
                saved.getShiftCode2(), saved.getShift2From(), saved.getShift2To(), saved.getGraceInTime(), saved.getGraceOutTime(),
                saved.getCreBy(), new Date(), "SHIFTMASTER", saved.getEffectiveFrom(), saved.getShiftGrp(),
                saved.getWorkHours() != null ? saved.getWorkHours().intValue() : 8
            );
        } catch (org.springframework.dao.DataAccessException failure) {
            if (legacyReadOnly) throw failure;
        }

        enrichShifts(Collections.singletonList(saved));
        return saved;
    }

    public void deleteShift(Integer shiftId) {
        var before = audit.before(SHIFT, shiftId);
        shiftRepository.deleteById(shiftId);
        shiftRepository.flush();
        audit.deleted(SHIFT, before, shiftId);
    }
}
