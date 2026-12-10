package com.attendance.service;

import com.attendance.dto.DepartmentAttendanceStatusDto;
import com.attendance.dto.MissedPunchRequest;
import com.attendance.entity.*;
import com.attendance.repository.*;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
@Transactional
public class AttendanceService {

    @Autowired
    private ManualAudit audit;

    @Autowired
    private TATimeAttendDataRepository attendDataRepository;

    @Autowired
    private TATimeAttendEntryRepository attendEntryRepository;

    @Autowired
    private TATimeAttendSummryRepository attendSummryRepository;

    @Autowired
    private TAEmployeeRepository employeeRepository;

    @Autowired
    private TADepartmentRepository departmentRepository;

    @Autowired
    private TALocationRepository locationRepository;

    @Autowired
    private TAMobRegRepository mobRegRepository;

    @Autowired
    private TAAppRegRepository appRegRepository;

    @Autowired
    private TALeaveApplyRepository leaveApplyRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    // Search Clock IN / OUT Punches
    public List<TATimeAttendData> searchPunchedDetails(String empNo, Integer shop, Integer location, Date fromDate, Date toDate, Integer inOrOut) {
        return attendDataRepository.searchPunchedDetails(empNo, shop, location, fromDate, toDate, inOrOut);
    }

    // Save Missed IN / OUT or Permission / Out Duty Entry (Flexible JSON Map)
    public TATimeAttendEntry saveManualAdjustment(Map<String, Object> body, String username) {
        String empNo = body.get("empNo") != null ? body.get("empNo").toString().trim() : null;
        if (empNo == null || empNo.isEmpty()) {
            throw new IllegalArgumentException("Employee number is required");
        }

        TAEmployee emp = employeeRepository.findByEmpNo(empNo)
                .orElseThrow(() -> new RuntimeException("Employee not found with No: " + empNo));

        String dateStr = null;
        if (body.get("entryDate") != null) dateStr = body.get("entryDate").toString();
        else if (body.get("date") != null) dateStr = body.get("date").toString();

        ZoneId zone = ZoneId.systemDefault();
        LocalDate date;
        try {
            date = dateStr == null || dateStr.isBlank() ? LocalDate.now(zone) : LocalDate.parse(dateStr.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Enter a valid attendance date (YYYY-MM-DD).", ex);
        }
        Date trntDate = Date.from(date.atStartOfDay(zone).toInstant());

        String timeStr = "08:00";
        if (body.get("entryTime") != null && !body.get("entryTime").toString().trim().isEmpty()) {
            timeStr = body.get("entryTime").toString().trim();
        } else if (body.get("time") != null && !body.get("time").toString().trim().isEmpty()) {
            timeStr = body.get("time").toString().trim();
        }

        Date trntTime = parseDateWithTime(date, timeStr, zone);

        String timeToStr = null;
        if (body.get("entryTimeTo") != null && !body.get("entryTimeTo").toString().trim().isEmpty()) {
            timeToStr = body.get("entryTimeTo").toString().trim();
        } else if (body.get("timeTo") != null && !body.get("timeTo").toString().trim().isEmpty()) {
            timeToStr = body.get("timeTo").toString().trim();
        }

        Date trntTimeTo = timeToStr != null ? parseDateWithTime(date, timeToStr, zone) : null;

        String rawType = "1";
        if (body.get("entryType") != null) rawType = body.get("entryType").toString();
        else if (body.get("type") != null) rawType = body.get("type").toString();

        String dbType = attendanceEntryType(rawType);
        if (dbType == null) {
            throw new IllegalArgumentException("Select a valid attendance adjustment type.");
        }

        String remarks = null;
        if (body.get("reason") != null) remarks = body.get("reason").toString();
        else if (body.get("remarks") != null) remarks = body.get("remarks").toString();

        String workLoc = body.get("workLocation") != null ? body.get("workLocation").toString() : null;
        String noOfHrs = body.get("noOfHrs") != null ? body.get("noOfHrs").toString() : null;

        if ((noOfHrs == null || noOfHrs.trim().isEmpty()) && trntTime != null && trntTimeTo != null && trntTimeTo.after(trntTime)) {
            long diffMins = (trntTimeTo.getTime() - trntTime.getTime()) / (1000 * 60);
            int h = (int) (diffMins / 60);
            int m = (int) (diffMins % 60);
            noOfHrs = String.format("%d:%02d", h, m);
        }

        TATimeAttendEntry entry = new TATimeAttendEntry();
        entry.setCntryCd(1);
        entry.setEmpNo(emp.getEmpNo());
        entry.setEmpSeq(emp.getEmpSeq());
        entry.setDocDt(new Date());
        entry.setTransactionDate(trntDate);
        entry.setTransactionTime(trntTime);
        entry.setTransactionTimeTo(trntTimeTo);
        entry.setTransactionType(dbType);
        entry.setRemarks(remarks);
        entry.setWorkLocation(workLoc != null ? workLoc : remarks);
        entry.setNoOfHrs(noOfHrs);
        entry.setStatus("A");
        entry.setCreBy(username != null ? username : "ADMIN");
        entry.setCreDt(new Date());
        entry.setAuthType("MISINOUT");

        if ("P".equals(dbType) || "C".equals(dbType)) {
            entry.setWorkStartTime(trntTime);
            entry.setWorkEndTime(trntTimeTo);
        }

        TATimeAttendEntry saved = attendEntryRepository.save(entry);

        // Also add punch to live biometric data for Missed IN or Missed OUT (matching legacy AttendanceMasterBean.saveMissedInOrOut)
        if ("1".equals(dbType) || "2".equals(dbType)) {
            int punchType = "1".equals(dbType) ? 1 : 2;
            TATimeAttendDataId dataId = new TATimeAttendDataId(emp.getEmpSeq(), trntDate, trntTime, punchType);
            if (!attendDataRepository.existsById(dataId)) {
                TATimeAttendData data = new TATimeAttendData();
                data.setId(dataId);
                data.setCntryCd(1);
                data.setCompCd(1);
                data.setEmpNo(emp.getEmpNo());
                data.setTaStatus("A");
                data.setShop(emp.getDeptCode());
                data.setLocation(emp.getLocCode());
                if (emp.getDeptCode() != null) {
                    departmentRepository.findById(emp.getDeptCode()).ifPresent(d -> data.setShopName(d.getDeptName()));
                }
                if (emp.getLocCode() != null) {
                    locationRepository.findById(emp.getLocCode()).ifPresent(l -> {
                        data.setLocationName(l.getLocDesc());
                        if (l.getLatitude() != null) data.setLatitude(l.getLatitude());
                        if (l.getLongitude() != null) data.setLongitude(l.getLongitude());
                    });
                }
                if (body.get("latitude") != null) data.setLatitude(body.get("latitude").toString());
                if (body.get("longitude") != null) data.setLongitude(body.get("longitude").toString());
                data.setAuthType("MISINOUT");
                data.setCreBy(username != null ? username : "ADMIN");
                data.setCreDt(new Date());
                data.setRemarks(remarks != null ? remarks : ("Missed " + ("1".equals(dbType) ? "IN" : "OUT")));
                entityManager.persist(data);
            }
        }

        audit.savedWithReason(ManualAudit.RecordType.ATTENDANCE_ADJUSTMENT, null, saved.getRemarks(), saved.getDocNo());
        return saved;
    }

    private Date parseDateWithTime(LocalDate date, String time, ZoneId zone) {
        try {
            return Date.from(date.atTime(LocalTime.parse(time.trim())).atZone(zone).toInstant());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Enter a valid attendance time (HH:mm).", ex);
        }
    }

    private String attendanceEntryType(String type) {
        return switch (type.trim().toUpperCase(Locale.ROOT)) {
            case "IN", "1" -> "1";
            case "OUT", "2" -> "2";
            case "PERMISSION", "P" -> "P";
            case "OUT_DUTY", "C", "O" -> "C";
            default -> null;
        };
    }

    public void deleteManualAdjustment(Integer docNo) {
        var before = audit.before(ManualAudit.RecordType.ATTENDANCE_ADJUSTMENT, docNo);
        Optional<TATimeAttendEntry> opt = attendEntryRepository.findById(docNo);
        if (opt.isPresent()) {
            TATimeAttendEntry e = opt.get();
            // Also remove corresponding MISINOUT punch from ta_time_attend_data if present
            if (("1".equals(e.getTransactionType()) || "2".equals(e.getTransactionType()))
                    && e.getEmpSeq() != null && e.getTransactionDate() != null && e.getTransactionTime() != null) {
                boolean stillUsed = attendEntryRepository
                        .existsByEmpSeqAndTransactionDateAndTransactionTimeAndTransactionTypeAndStatusAndDocNoNot(
                                e.getEmpSeq(), e.getTransactionDate(), e.getTransactionTime(),
                                e.getTransactionType(), "A", docNo);
                if (!stillUsed) {
                    int punchType = "1".equals(e.getTransactionType()) ? 1 : 2;
                    TATimeAttendDataId dataId = new TATimeAttendDataId(e.getEmpSeq(), e.getTransactionDate(), e.getTransactionTime(), punchType);
                    attendDataRepository.findById(dataId)
                            .filter(punch -> "MISINOUT".equalsIgnoreCase(punch.getAuthType()))
                            .ifPresent(attendDataRepository::delete);
                }
            }
            attendEntryRepository.deleteById(docNo);
            audit.deleted(ManualAudit.RecordType.ATTENDANCE_ADJUSTMENT, before, docNo);
        }
    }

    // Save Missed IN / OUT or Permission / Out Duty Entry (Legacy DTO)
    public TATimeAttendEntry saveAttendanceEntry(MissedPunchRequest req, String username) {
        TAEmployee emp = employeeRepository.findByEmpNo(req.getEmpNo())
                .orElseThrow(() -> new RuntimeException("Employee not found with No: " + req.getEmpNo()));

        TATimeAttendEntry entry = new TATimeAttendEntry();
        entry.setCntryCd(1);
        entry.setEmpNo(emp.getEmpNo());
        entry.setEmpSeq(emp.getEmpSeq());
        entry.setDocDt(new Date());
        entry.setTransactionDate(req.getDate() != null ? req.getDate() : new Date());
        entry.setTransactionTime(req.getTime() != null ? req.getTime() : new Date());
        entry.setTransactionTimeTo(req.getTimeTo());
        entry.setTransactionType(req.getType() != null ? req.getType() : "1");
        entry.setRemarks(req.getRemarks());
        entry.setWorkLocation(req.getWorkLocation());
        entry.setStatus("A");
        entry.setCreBy(username != null ? username : "ADMIN");
        entry.setCreDt(new Date());
        entry.setAuthType("MANUAL");

        return attendEntryRepository.save(entry);
    }

    // Search Missed Punches, Permissions, and Out Duties
    public List<TATimeAttendEntry> searchAttendanceEntries(String empNo, String type, Date fromDate, Date toDate) {
        if (type == null || type.isBlank()) {
            return attendEntryRepository.searchEntries(empNo, null, fromDate, toDate);
        }
        String dbType = attendanceEntryType(type);
        return dbType == null ? List.of() : attendEntryRepository.searchEntries(empNo, dbType, fromDate, toDate);
    }

    // Search Summary for Employee in Date Range
    public List<TATimeAttendSummry> getAttendanceSummary(String empNo, Date startDate, Date endDate) {
        return attendSummryRepository.findByEmpNoAndDateRange(empNo, startDate, endDate);
    }

    // Department-wise Attendance Live Status
    public List<DepartmentAttendanceStatusDto> getDepartmentAttendanceMetrics(Date date) {
        List<TADepartment> depts = departmentRepository.findByStatus("A");
        List<TATimeAttendSummry> summaries = attendSummryRepository.findByTrntDate(date);
        List<TALeaveApply> activeLeaves = leaveApplyRepository.findAllApprovedLeavesForPeriod(date, date);

        // Also check raw biometric/manual punches and manual entries for the target date
        List<TATimeAttendData> rawPunches = attendDataRepository.searchPunchedDetails(null, null, null, date, date, null);
        Set<String> punchedTodayEmpNos = new HashSet<>();
        for (TATimeAttendData p : rawPunches) {
            if (p.getEmpNo() != null) punchedTodayEmpNos.add(p.getEmpNo());
        }

        List<TATimeAttendEntry> manualEntries = attendEntryRepository.searchEntries(null, null, date, date);
        Set<String> manualDutyEmpNos = new HashSet<>();
        for (TATimeAttendEntry e : manualEntries) {
            if (e.getEmpNo() != null) {
                if ("1".equals(e.getTransactionType()) || "2".equals(e.getTransactionType())) {
                    punchedTodayEmpNos.add(e.getEmpNo());
                } else if ("C".equalsIgnoreCase(e.getTransactionType()) || "O".equalsIgnoreCase(e.getTransactionType())) {
                    manualDutyEmpNos.add(e.getEmpNo());
                }
            }
        }

        Set<String> onLeaveEmpNos = new HashSet<>();
        for (TALeaveApply lv : activeLeaves) {
            if (lv.getEmpNo() != null) {
                if ("APPROVED".equalsIgnoreCase(lv.getResumptionStatus())
                        && lv.getResumptionDate() != null
                        && !date.before(lv.getResumptionDate())) {
                    continue;
                }
                onLeaveEmpNos.add(lv.getEmpNo());
            }
        }

        Map<Integer, List<TATimeAttendSummry>> summaryByDept = new HashMap<>();

        for (TATimeAttendSummry s : summaries) {
            Optional<TAEmployee> empOpt = employeeRepository.findByEmpNo(s.getEmpNo());
            if (empOpt.isPresent() && empOpt.get().getDeptCode() != null) {
                summaryByDept.computeIfAbsent(empOpt.get().getDeptCode(), k -> new ArrayList<>()).add(s);
            }
        }

        List<DepartmentAttendanceStatusDto> results = new ArrayList<>();

        for (TADepartment d : depts) {
            List<TAEmployee> deptEmployees = employeeRepository.findByDeptCodeAndStatus(d.getDeptCode(), "A");
            long total = deptEmployees.size();

            List<TATimeAttendSummry> deptSummaries = summaryByDept.getOrDefault(d.getDeptCode(), Collections.emptyList());
            Set<String> countedEmps = new HashSet<>();

            long present = 0;
            long onLeave = 0;
            long outDuty = 0;

            for (TATimeAttendSummry s : deptSummaries) {
                if (s.getEmpNo() == null) continue;
                if (s.getTime01InTime() != null || s.getTime02InTime() != null || punchedTodayEmpNos.contains(s.getEmpNo())) {
                    present++;
                    countedEmps.add(s.getEmpNo());
                } else if (s.getLeaveCode() != null || onLeaveEmpNos.contains(s.getEmpNo())) {
                    onLeave++;
                    countedEmps.add(s.getEmpNo());
                } else if ((s.getOutDutyHours() != null && s.getOutDutyHours() > 0) || manualDutyEmpNos.contains(s.getEmpNo())) {
                    outDuty++;
                    countedEmps.add(s.getEmpNo());
                }
            }

            for (TAEmployee emp : deptEmployees) {
                String eNo = emp.getEmpNo();
                if (eNo == null || countedEmps.contains(eNo)) continue;
                if (punchedTodayEmpNos.contains(eNo)) {
                    present++;
                    countedEmps.add(eNo);
                } else if (onLeaveEmpNos.contains(eNo)) {
                    onLeave++;
                    countedEmps.add(eNo);
                } else if (manualDutyEmpNos.contains(eNo)) {
                    outDuty++;
                    countedEmps.add(eNo);
                }
            }

            long absent = Math.max(0, total - (present + onLeave + outDuty));

            results.add(new DepartmentAttendanceStatusDto(
                    d.getDeptCode(),
                    d.getDeptName(),
                    total,
                    present,
                    absent,
                    onLeave,
                    outDuty
            ));
        }

        return results;
    }

    // User Mobile Registration Reset / Deletion (Legacy user-deletion.xhtml + MobilePunchRegistrationLog)
    public void resetMobileDeviceBinding(String empNo, String reason, String adminUser) {
        changeMobileDeviceBinding(empNo, reason, adminUser, false);
    }

    private void changeMobileDeviceBinding(String empNo, String reason, String adminUser, boolean delete) {
        var before = audit.before(ManualAudit.RecordType.MOBILE_REGISTRATION, empNo);
        Optional<TAMobReg> mobRegOpt = mobRegRepository.findByEmpNo(empNo);
        if (mobRegOpt.isPresent()) {
            TAMobReg reg = mobRegOpt.get();
            // Save audit log to ta_mob_reg_log (Legacy AttendaceDaoImpl.saveUserLog)
            try {
                jdbcTemplate.update(
                    "INSERT INTO ta_mob_reg_log (CNTRYCD, EMPNO, FINGER_ID, REG_DATE, UPD_DATE, STATUS, PROG_ID, AUTH_TYPE, LATITUDE, LONGITUDE, DEVICE_ID, CRE_DT, VERSION, PIN_NO, CRE_BY, REMARKS) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    reg.getCntryCd() != null ? reg.getCntryCd() : 1,
                    reg.getEmpNo(),
                    reg.getFingerId(),
                    reg.getRegDate(),
                    new Date(),
                    "D",
                    "USERDELETION",
                    reg.getAuthType(),
                    reg.getLatitude(),
                    reg.getLongitude(),
                    reg.getDeviceId(),
                    new Date(),
                    reg.getVersion(),
                    reg.getPinNo(),
                    adminUser != null ? adminUser : "ADMIN",
                    (reason != null && !reason.trim().isEmpty()) ? reason.trim() : "Device reset by Administrator"
                );
            } catch (Exception ignored) {}

            if (delete) {
                mobRegRepository.delete(reg);
            } else {
                reg.setStatus("D");
                reg.setUpdDate(new Date());
                mobRegRepository.save(reg);
            }
            audit.record("MOBILE_REGISTRATION", empNo, delete ? "DELETE" : "RESET", before,
                    delete ? null : Map.of("STATUS", "D"), reason);
        }
    }

    public void deleteMobileDeviceRegistration(String empNo, String reason, String adminUser) {
        changeMobileDeviceBinding(empNo, reason, adminUser, true);
    }

    public TAMobReg saveMobileRegistration(Map<String, Object> body) {
        String empNo = body.get("empNo") != null ? body.get("empNo").toString().trim() : null;
        if (empNo == null || empNo.isEmpty()) {
            throw new RuntimeException("Employee No is required for mobile registration");
        }
        var before = audit.before(ManualAudit.RecordType.MOBILE_REGISTRATION, empNo);
        TAMobReg reg = mobRegRepository.findByEmpNo(empNo).orElse(new TAMobReg());
        reg.setEmpNo(empNo);
        reg.setCntryCd(1);
        String rawAuth = body.get("authType") != null ? body.get("authType").toString().trim() : "BIO_GPS";
        if (rawAuth.length() > 15) rawAuth = rawAuth.substring(0, 15);
        reg.setAuthType(rawAuth);
        String rawDev = body.get("deviceId") != null ? body.get("deviceId").toString().trim() : ("DEV-KW-" + empNo);
        if (rawDev.length() > 45) rawDev = rawDev.substring(0, 45);
        reg.setDeviceId(rawDev);
        reg.setFingerId(body.get("fingerId") != null ? body.get("fingerId").toString() : ("FGR-" + empNo));
        reg.setLatitude(body.get("latitude") != null ? body.get("latitude").toString() : "29.375900");
        reg.setLongitude(body.get("longitude") != null ? body.get("longitude").toString() : "47.977400");
        reg.setVersion(body.get("version") != null ? body.get("version").toString() : "2.1.0");
        reg.setProgId("MOBREG");
        reg.setStatus(body.get("status") != null ? body.get("status").toString() : "A");
        if (reg.getRegDate() == null) reg.setRegDate(new Date());
        if (reg.getCreDt() == null) reg.setCreDt(new Date());
        reg.setUpdDate(new Date());
        TAMobReg saved = mobRegRepository.save(reg);
        audit.saved(ManualAudit.RecordType.MOBILE_REGISTRATION, before, empNo);
        return saved;
    }

    // List Mobile Registrations (with optional empNo filter)
    public List<Map<String, Object>> getMobileRegistrations(String empNoFilter) {
        List<TAMobReg> list = mobRegRepository.findAll();
        var blocked = new HashSet<>(jdbcTemplate.queryForList("SELECT employee_no FROM ta_mobile_punch_block", String.class));
        List<Map<String, Object>> result = new ArrayList<>();
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
        String filter = (empNoFilter != null && !empNoFilter.trim().isEmpty()) ? empNoFilter.trim().toLowerCase() : null;

        for (TAMobReg reg : list) {
            if (filter != null && (reg.getEmpNo() == null || !reg.getEmpNo().toLowerCase().contains(filter))) {
                continue;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("mobRegId", reg.getEmpNo());
            map.put("empNo", reg.getEmpNo());
            Optional<TAEmployee> eOpt = employeeRepository.findByEmpNo(reg.getEmpNo());
            map.put("empName", eOpt.map(TAEmployee::getEmpName).orElse("Employee #" + reg.getEmpNo()));
            map.put("deviceModel", reg.getAuthType() != null ? reg.getAuthType() : "Smartphone");
            map.put("authType", reg.getAuthType() != null ? reg.getAuthType() : "Smartphone");
            map.put("deviceId", reg.getDeviceId() != null ? reg.getDeviceId() : "-");
            map.put("status", reg.getStatus() != null ? reg.getStatus() : "A");
            map.put("pinEnabled", hasActiveMobilePin(reg));
            map.put("punchesStopped", blocked.contains(reg.getEmpNo()));
            map.put("regDate", reg.getRegDate() != null ? df.format(reg.getRegDate()) : "-");
            result.add(map);
        }
        return result;
    }

    public void setMobilePunchesStopped(String empNo, boolean stopped, String reason) {
        String employeeNo = mobRegRepository.findByEmpNo(empNo).map(TAMobReg::getEmpNo)
                .orElseThrow(() -> new IllegalArgumentException("Mobile registration was not found."));
        String note = reason == null ? null : reason.strip();
        if (note != null && note.length() > 500) {
            throw new IllegalArgumentException("Enter a reason up to 500 characters.");
        }
        int changed;
        if (stopped) {
            try {
                changed = jdbcTemplate.update("INSERT INTO ta_mobile_punch_block (employee_no) VALUES (?)", employeeNo);
            } catch (org.springframework.dao.DuplicateKeyException alreadyStopped) {
                return;
            }
        } else {
            changed = jdbcTemplate.update("DELETE FROM ta_mobile_punch_block WHERE employee_no = ?", employeeNo);
        }
        if (changed > 0) {
            audit.record("MOBILE_REGISTRATION", employeeNo, stopped ? "STOP_PUNCHES" : "RESUME_PUNCHES",
                    Map.of("punchesStopped", !stopped), Map.of("punchesStopped", stopped), note);
        }
    }

    public int viewMobileRegistrationPin(String empNo) {
        TAMobReg registration = mobRegRepository.findByEmpNo(empNo)
                .filter(AttendanceService::hasActiveMobilePin)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No active PIN is configured."));
        audit.record("MOBILE_REGISTRATION", registration.getEmpNo(), "PIN_VIEW", null, null, null);
        return registration.getPinNo();
    }

    private static boolean hasActiveMobilePin(TAMobReg registration) {
        return "A".equalsIgnoreCase(registration.getStatus())
                && registration.getPinNo() != null && registration.getPinNo() > 0;
    }

    private TAAppReg findAppReg(String empNoOrUserId) {
        String key = empNoOrUserId != null ? empNoOrUserId.trim() : "";
        return appRegRepository.findByEmpNo(key)
                .or(() -> appRegRepository.findByUserId(key))
                .orElseThrow(() -> new IllegalArgumentException("User account does not exist. Register it in User Management."));
    }

    // Get single user role details by Employee No or User ID
    public Map<String, Object> getUserRoleDetails(String empNo) {
        TAAppReg reg = findAppReg(empNo);

        String effectiveEmpNo = reg.getEmpNo() != null ? reg.getEmpNo() : reg.getUserId();
        Optional<TAEmployee> empOpt = employeeRepository.findByEmpNo(effectiveEmpNo);
        TAEmployee emp = empOpt.orElse(null);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("empNo", effectiveEmpNo);
        data.put("userId", reg.getUserId());
        data.put("empName", emp != null && emp.getEmpName() != null ? emp.getEmpName() : (reg.getName() != null ? reg.getName() : "-"));
        data.put("designation", emp != null ? resolveDesignationName(emp.getDesigCode()) : "-");

        String deptName = "-";
        if (emp != null && emp.getDeptCode() != null) {
            deptName = departmentRepository.findById(emp.getDeptCode())
                    .map(TADepartment::getDeptName)
                    .orElse("Dept #" + emp.getDeptCode());
        }
        data.put("department", deptName);
        int roleId = reg.getUserRole() != null ? reg.getUserRole() : 1;
        data.put("role", roleId);
        data.put("roleName", roleId == 2 ? "Admin" : (roleId == 3 ? "Manager" : "User"));
        data.put("status", reg.getStatus());

        return data;
    }

    // List all users with their roles
    public List<Map<String, Object>> getAllUserRoles() {
        List<TAAppReg> list = appRegRepository.findAll();
        List<Map<String, Object>> result = new ArrayList<>();
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm");

        for (TAAppReg reg : list) {
            Map<String, Object> map = new LinkedHashMap<>();
            String effectiveEmpNo = reg.getEmpNo() != null ? reg.getEmpNo() : reg.getUserId();
            map.put("empNo", effectiveEmpNo);
            map.put("userId", reg.getUserId());

            Optional<TAEmployee> eOpt = employeeRepository.findByEmpNo(effectiveEmpNo);
            TAEmployee emp = eOpt.orElse(null);

            map.put("empName", emp != null && emp.getEmpName() != null ? emp.getEmpName() : (reg.getName() != null ? reg.getName() : "-"));
            map.put("designation", emp != null ? resolveDesignationName(emp.getDesigCode()) : "-");

            String deptName = "-";
            if (emp != null && emp.getDeptCode() != null) {
                deptName = departmentRepository.findById(emp.getDeptCode())
                        .map(TADepartment::getDeptName)
                        .orElse("Dept #" + emp.getDeptCode());
            }
            map.put("department", deptName);

            int roleId = reg.getUserRole() != null ? reg.getUserRole() : 1;
            map.put("role", roleId);
            map.put("roleName", roleId == 2 ? "Admin" : (roleId == 3 ? "Manager" : "User"));
            map.put("status", reg.getStatus() != null ? reg.getStatus() : "A");
            map.put("updBy", reg.getUpdBy() != null ? reg.getUpdBy() : "-");
            map.put("updDt", reg.getUpdDt() != null ? df.format(reg.getUpdDt()) : "-");

            result.add(map);
        }
        return result;
    }

    private String resolveDesignationName(String desigCode) {
        if (desigCode == null || desigCode.trim().isEmpty()) return "-";
        try {
            List<?> list = entityManager.createNativeQuery("SELECT DesgDesc FROM tav_desig WHERE DesgCode = :code")
                    .setParameter("code", desigCode.trim())
                    .getResultList();
            if (!list.isEmpty() && list.get(0) != null) {
                return list.get(0).toString().replace('?', '-').trim();
            }
        } catch (Exception ignored) {}
        return "Designation #" + desigCode;
    }

    // Assign Role to User
    public void assignUserRole(String empNo, Integer newRole, String adminUser) {
        TAAppReg appReg = findAppReg(empNo);
        Integer previousRole = appReg.getUserRole();
        appReg.setUserRole(newRole);
        appReg.setUpdBy(adminUser);
        appReg.setUpdDt(new Date());
        appRegRepository.save(appReg);
        audit.record("USER_ROLE", appReg.getUserId(), "UPDATE",
                Map.of("role", previousRole), Map.of("role", newRole), null);
    }
}
