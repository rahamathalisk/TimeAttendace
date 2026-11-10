package com.attendance.service;

import com.attendance.dto.LeaveActionRequest;
import com.attendance.dto.LeaveApplyRequest;
import com.attendance.dto.LeaveBalanceRequest;
import com.attendance.entity.*;
import com.attendance.repository.*;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;

@Service
@Transactional
public class LeaveService {

    public static final BigDecimal KUWAIT_MAX_ACCUMULATION_DAYS = new BigDecimal("90.00");
    public static final BigDecimal KUWAIT_MONTHLY_ACCRUAL_DAYS = new BigDecimal("2.50");

    @Autowired
    private TALeaveTypeRepository leaveTypeRepository;

    @Autowired
    private TALeaveBalanceRepository leaveBalanceRepository;

    @Autowired
    private TALeaveApplyRepository leaveApplyRepository;

    @Autowired
    private TALeaveActionLogRepository leaveActionLogRepository;

    @Autowired
    private TALeaveAccrualLogRepository leaveAccrualLogRepository;

    @Autowired
    private TAEmployeeRepository employeeRepository;

    @Autowired
    private TADepartmentRepository departmentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PostConstruct
    public void initKuwaitLeaveSchemaAndAccrual() {
        try {
            // 1. Add EXCESS_DAYS column to ta_leave_balance if not exists
            Integer excessCol = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ta_leave_balance' AND COLUMN_NAME = 'EXCESS_DAYS'",
                    Integer.class);
            if (excessCol != null && excessCol == 0) {
                jdbcTemplate.execute("ALTER TABLE ta_leave_balance ADD COLUMN `EXCESS_DAYS` decimal(6,2) NOT NULL DEFAULT 0.00");
            }

            // 2. Add LAST_ACCRUAL_MONTH column to ta_leave_balance if not exists
            Integer monthCol = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ta_leave_balance' AND COLUMN_NAME = 'LAST_ACCRUAL_MONTH'",
                    Integer.class);
            if (monthCol != null && monthCol == 0) {
                jdbcTemplate.execute("ALTER TABLE ta_leave_balance ADD COLUMN `LAST_ACCRUAL_MONTH` varchar(7) DEFAULT NULL");
            }

            // 3. Create ta_leave_accrual_log table if not exists
            jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS `ta_leave_accrual_log` (" +
                    "  `ACCRUAL_ID` int NOT NULL AUTO_INCREMENT," +
                    "  `EMPSEQ` int NOT NULL," +
                    "  `EMPNO` varchar(10) NOT NULL," +
                    "  `EMP_NAME` varchar(100) DEFAULT NULL," +
                    "  `LEAVE_TYPE_ID` int NOT NULL," +
                    "  `LEAVE_CODE` varchar(20) DEFAULT NULL," +
                    "  `LEAVE_YEAR` int NOT NULL," +
                    "  `ACCRUAL_MONTH` varchar(7) DEFAULT NULL," +
                    "  `ACCRUAL_TYPE` varchar(30) NOT NULL," +
                    "  `DAYS_ADDED` decimal(6,2) NOT NULL DEFAULT 0.00," +
                    "  `DAYS_CREDITED` decimal(6,2) NOT NULL DEFAULT 0.00," +
                    "  `DAYS_IGNORED_ABOVE_90` decimal(6,2) NOT NULL DEFAULT 0.00," +
                    "  `BALANCE_BEFORE` decimal(6,2) NOT NULL DEFAULT 0.00," +
                    "  `BALANCE_AFTER` decimal(6,2) NOT NULL DEFAULT 0.00," +
                    "  `TOTAL_EXCESS_TRACKED` decimal(6,2) NOT NULL DEFAULT 0.00," +
                    "  `REMARKS` varchar(500) DEFAULT NULL," +
                    "  `CRE_BY` varchar(30) DEFAULT NULL," +
                    "  `CRE_DT` timestamp NULL DEFAULT CURRENT_TIMESTAMP," +
                    "  PRIMARY KEY (`ACCRUAL_ID`)," +
                    "  KEY `IDX_ACCRUAL_EMP` (`EMPNO`, `LEAVE_YEAR`)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
            );
        } catch (Exception ignored) {
        }
    }

    // Automatically run on the 1st of every month at 00:05 AM (and daily check at 01:00 AM)
    @Scheduled(cron = "0 5 0 1 * ?")
    @Scheduled(cron = "0 0 1 * * ?")
    public void scheduledMonthlyLeaveAccrual() {
        runMonthlyLeaveAccrual("SYSTEM_AUTO", null);
    }

    /**
     * Unified helper to fetch or initialize an employee's leave balance for a given year,
     * carrying forward any positive remaining balance from the prior year as openingBalance.
     */
    private TALeaveBalance getOrCreateEmployeeBalance(TAEmployee emp, TALeaveType leaveType, int year, String username) {
        return leaveBalanceRepository
                .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(emp.getEmpSeq(), leaveType.getLeaveTypeId(), year, "A")
                .orElseGet(() -> {
                    BigDecimal carryForward = BigDecimal.ZERO;
                    Optional<TALeaveBalance> prevYearBal = leaveBalanceRepository
                            .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(emp.getEmpSeq(), leaveType.getLeaveTypeId(), year - 1, "A");
                    if (prevYearBal.isPresent() && prevYearBal.get().getBalanceDays() != null
                            && prevYearBal.get().getBalanceDays().compareTo(BigDecimal.ZERO) > 0) {
                        carryForward = prevYearBal.get().getBalanceDays();
                    }

                    TALeaveBalance nb = new TALeaveBalance();
                    nb.setCntryCd(1);
                    nb.setEmpSeq(emp.getEmpSeq());
                    nb.setEmpNo(emp.getEmpNo());
                    nb.setLeaveType(leaveType);
                    nb.setLeaveYear(year);
                    nb.setOpeningBalance(carryForward);
                    nb.setEntitledDays(leaveType.getMaxDaysPerYear() != null ? leaveType.getMaxDaysPerYear() : BigDecimal.ZERO);
                    nb.setAccruedDays(BigDecimal.ZERO);
                    nb.setUsedDays(BigDecimal.ZERO);
                    nb.setPendingDays(BigDecimal.ZERO);
                    nb.setExcessDays(BigDecimal.ZERO);
                    nb.setStatus("A");
                    nb.setCreBy(username != null ? username : "SYSTEM");
                    nb.setCreDt(new Date());
                    enforceKuwait90DayCapOnBalance(nb);
                    return leaveBalanceRepository.save(nb);
                });
    }

    /**
     * Kuwait Labour Law Monthly Leave Accrual:
     * Automatically adds +2.5 days per month to each active employee's Annual Leave balance.
     * Caps total usable accumulation at 90 days; any leave above 90 days is ignored from usable balance
     * and tracked in EXCESS_DAYS and ta_leave_accrual_log.
     */
    public Map<String, Object> runMonthlyLeaveAccrual(String username, String targetMonthOpt) {
        String currentMonth = (targetMonthOpt != null && !targetMonthOpt.trim().isEmpty())
                ? targetMonthOpt.trim()
                : new SimpleDateFormat("yyyy-MM").format(new Date());
        int currentYear = Integer.parseInt(currentMonth.substring(0, 4));

        Optional<TALeaveType> annualTypeOpt = leaveTypeRepository.findByLeaveCodeAndStatus("ANNUAL", "A");
        if (annualTypeOpt.isEmpty()) {
            List<TALeaveType> allTypes = leaveTypeRepository.findByStatus("A");
            annualTypeOpt = allTypes.stream().filter(t -> "ANNUAL".equalsIgnoreCase(t.getLeaveCode())).findFirst();
        }
        if (annualTypeOpt.isEmpty()) {
            return Map.of("processedCount", 0, "message", "Annual Leave type not configured.");
        }

        TALeaveType annualType = annualTypeOpt.get();
        List<TAEmployee> activeEmployees = employeeRepository.findByStatus("A");

        int processedCount = 0;
        int cappedCount = 0;
        int skippedAlreadyAccrued = 0;

        for (TAEmployee emp : activeEmployees) {
            TALeaveBalance bal = getOrCreateEmployeeBalance(emp, annualType, currentYear, username);

            if (currentMonth.equals(bal.getLastAccrualMonth())) {
                skippedAlreadyAccrued++;
                continue;
            }

            BigDecimal balanceBefore = calculateAccumulatedPool(bal);
            BigDecimal currentAccrued = bal.getAccruedDays() != null ? bal.getAccruedDays() : BigDecimal.ZERO;
            bal.setAccruedDays(currentAccrued.add(KUWAIT_MONTHLY_ACCRUAL_DAYS));
            bal.setLastAccrualMonth(currentMonth);

            // Enforce 90-day Kuwait Labour Law Cap
            BigDecimal ignoredAbove90 = enforceKuwait90DayCapOnBalance(bal);
            BigDecimal daysCredited = KUWAIT_MONTHLY_ACCRUAL_DAYS.subtract(ignoredAbove90);
            if (daysCredited.compareTo(BigDecimal.ZERO) < 0) {
                daysCredited = BigDecimal.ZERO;
            }
            if (ignoredAbove90.compareTo(BigDecimal.ZERO) > 0) {
                cappedCount++;
            }

            BigDecimal balanceAfter = calculateAccumulatedPool(bal);
            bal.setUpdBy(username);
            bal.setUpdDt(new Date());
            TALeaveBalance savedBal = leaveBalanceRepository.save(bal);

            // Track accrual & cap record
            TALeaveAccrualLog log = new TALeaveAccrualLog();
            log.setEmpSeq(emp.getEmpSeq());
            log.setEmpNo(emp.getEmpNo());
            log.setEmpName(emp.getEmpName());
            log.setLeaveTypeId(annualType.getLeaveTypeId());
            log.setLeaveCode(annualType.getLeaveCode());
            log.setLeaveYear(currentYear);
            log.setAccrualMonth(currentMonth);
            log.setAccrualType("MONTHLY_ACCRUAL");
            log.setDaysAdded(KUWAIT_MONTHLY_ACCRUAL_DAYS);
            log.setDaysCredited(daysCredited);
            log.setDaysIgnoredAbove90(ignoredAbove90);
            log.setBalanceBefore(balanceBefore);
            log.setBalanceAfter(balanceAfter);
            log.setTotalExcessTracked(savedBal.getExcessDays());
            if (ignoredAbove90.compareTo(BigDecimal.ZERO) > 0) {
                log.setRemarks("Monthly +2.5d accrual (" + currentMonth + "): " + daysCredited + "d credited, " +
                        ignoredAbove90 + "d ignored above 90-day Kuwait Labour Law limit.");
            } else {
                log.setRemarks("Monthly +2.5d automatic accrual for " + currentMonth + " (Kuwait Labour Law).");
            }
            log.setCreBy(username);
            log.setCreDt(new Date());
            leaveAccrualLogRepository.save(log);

            processedCount++;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accrualMonth", currentMonth);
        result.put("processedEmployees", processedCount);
        result.put("cappedAt90Count", cappedCount);
        result.put("skippedAlreadyAccrued", skippedAlreadyAccrued);
        result.put("message", processedCount > 0
                ? ("Monthly accrual (+2.5 days) completed for " + processedCount + " employee(s) for " + currentMonth +
                   (cappedCount > 0 ? " (" + cappedCount + " capped at 90 days; excess tracked)." : "."))
                : ("All active employees have already received the +2.5 days accrual for " + currentMonth + "."));
        return result;
    }

    /**
     * Enforces Kuwait Labour Law 90-day maximum leave accumulation on Annual Leave.
     * Caps the net accumulated pool (opening + entitled + accrued - used) at 90.00 days
     * so that pending requests or subsequent rejections never push usable balance above 90 days.
     */
    private BigDecimal enforceKuwait90DayCapOnBalance(TALeaveBalance bal) {
        if (bal.getLeaveType() == null || !"ANNUAL".equalsIgnoreCase(bal.getLeaveType().getLeaveCode())) {
            return BigDecimal.ZERO;
        }

        BigDecimal opening = bal.getOpeningBalance() != null ? bal.getOpeningBalance() : BigDecimal.ZERO;
        BigDecimal entitled = bal.getEntitledDays() != null ? bal.getEntitledDays() : BigDecimal.ZERO;
        BigDecimal accrued = bal.getAccruedDays() != null ? bal.getAccruedDays() : BigDecimal.ZERO;
        BigDecimal used = bal.getUsedDays() != null ? bal.getUsedDays() : BigDecimal.ZERO;

        BigDecimal rawAccumulated = opening.add(entitled).add(accrued).subtract(used);
        if (rawAccumulated.compareTo(KUWAIT_MAX_ACCUMULATION_DAYS) <= 0) {
            return BigDecimal.ZERO;
        }

        BigDecimal excessNow = rawAccumulated.subtract(KUWAIT_MAX_ACCUMULATION_DAYS);
        BigDecimal remainingToTrim = excessNow;

        // Trim from accruedDays first, then entitledDays, then openingBalance
        if (accrued.compareTo(remainingToTrim) >= 0) {
            bal.setAccruedDays(accrued.subtract(remainingToTrim));
            remainingToTrim = BigDecimal.ZERO;
        } else {
            remainingToTrim = remainingToTrim.subtract(accrued);
            bal.setAccruedDays(BigDecimal.ZERO);
        }

        if (remainingToTrim.compareTo(BigDecimal.ZERO) > 0) {
            if (entitled.compareTo(remainingToTrim) >= 0) {
                bal.setEntitledDays(entitled.subtract(remainingToTrim));
                remainingToTrim = BigDecimal.ZERO;
            } else {
                remainingToTrim = remainingToTrim.subtract(entitled);
                bal.setEntitledDays(BigDecimal.ZERO);
            }
        }

        if (remainingToTrim.compareTo(BigDecimal.ZERO) > 0) {
            if (opening.compareTo(remainingToTrim) >= 0) {
                bal.setOpeningBalance(opening.subtract(remainingToTrim));
            } else {
                bal.setOpeningBalance(BigDecimal.ZERO);
            }
        }

        BigDecimal prevExcess = bal.getExcessDays() != null ? bal.getExcessDays() : BigDecimal.ZERO;
        bal.setExcessDays(prevExcess.add(excessNow));
        return excessNow;
    }

    private BigDecimal calculateAccumulatedPool(TALeaveBalance bal) {
        BigDecimal opening = bal.getOpeningBalance() != null ? bal.getOpeningBalance() : BigDecimal.ZERO;
        BigDecimal entitled = bal.getEntitledDays() != null ? bal.getEntitledDays() : BigDecimal.ZERO;
        BigDecimal accrued = bal.getAccruedDays() != null ? bal.getAccruedDays() : BigDecimal.ZERO;
        BigDecimal used = bal.getUsedDays() != null ? bal.getUsedDays() : BigDecimal.ZERO;
        return opening.add(entitled).add(accrued).subtract(used);
    }

    // Get Accrual & >90 Days Cap Logs
    public List<TALeaveAccrualLog> getAccrualLogs(String empNo) {
        if (empNo != null && !empNo.trim().isEmpty()) {
            return leaveAccrualLogRepository.findByEmpNoOrderByCreDtDesc(empNo.trim());
        }
        return leaveAccrualLogRepository.findTop100ByOrderByCreDtDesc();
    }

    // Get Active Leave Types
    public List<TALeaveType> getActiveLeaveTypes() {
        return leaveTypeRepository.findByStatus("A");
    }

    // Get Employee Leave Balances for Year
    public List<TALeaveBalance> getEmployeeBalances(String empNo, Integer year) {
        if (year == null) {
            Calendar cal = Calendar.getInstance();
            year = cal.get(Calendar.YEAR);
        }
        return leaveBalanceRepository.findByEmpNoAndLeaveYearAndStatus(empNo, year, "A");
    }

    private Date normalizeToMidnight(Date d) {
        Calendar cal = Calendar.getInstance();
        cal.setTime(d);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTime();
    }

    // Apply for Leave
    public TALeaveApply applyLeave(LeaveApplyRequest req, String username) {
        if (req.getEmpNo() == null || req.getEmpNo().trim().isEmpty()) {
            throw new RuntimeException("Employee number is required.");
        }
        if (req.getLeaveTypeId() == null) {
            throw new RuntimeException("Leave Type is required.");
        }
        if (req.getFromDate() == null || req.getToDate() == null) {
            throw new RuntimeException("Both From Date and To Date are required.");
        }

        Date fromDate = normalizeToMidnight(req.getFromDate());
        Date toDate = normalizeToMidnight(req.getToDate());

        if (toDate.before(fromDate)) {
            throw new RuntimeException("To Date cannot be earlier than From Date.");
        }

        // Recalculate totalDays on server to prevent negative or tampered values
        long diffDays = Math.round((toDate.getTime() - fromDate.getTime()) / (double) (1000 * 60 * 60 * 24)) + 1;
        BigDecimal totalDays = "Y".equalsIgnoreCase(req.getIsHalfDay())
                ? new BigDecimal("0.50")
                : BigDecimal.valueOf(diffDays);

        if (totalDays.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Requested leave days must be greater than zero.");
        }

        TAEmployee emp = employeeRepository.findByEmpNo(req.getEmpNo().trim())
                .orElseThrow(() -> new RuntimeException("Employee not found: " + req.getEmpNo()));

        TALeaveType leaveType = leaveTypeRepository.findById(req.getLeaveTypeId())
                .orElseThrow(() -> new RuntimeException("Invalid Leave Type ID: " + req.getLeaveTypeId()));

        // Check for overlapping PENDING, APPROVED, or RESUMED leave applications
        List<TALeaveApply> overlapping = leaveApplyRepository.findOverlappingActiveLeaves(emp.getEmpNo(), fromDate, toDate);
        if (!overlapping.isEmpty()) {
            TALeaveApply existing = overlapping.get(0);
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
            throw new RuntimeException("Leave dates overlap with existing application #" + existing.getDocNo() +
                    " (" + df.format(existing.getFromDate()) + " to " + df.format(existing.getToDate()) + ", Status: " + existing.getApprovalStatus() + ").");
        }

        // Calculate leave year
        Calendar cal = Calendar.getInstance();
        cal.setTime(fromDate);
        int leaveYear = cal.get(Calendar.YEAR);

        // Fetch or initialize balance
        TALeaveBalance balance = getOrCreateEmployeeBalance(emp, leaveType, leaveYear, username);

        // Validate remaining balance for paid leave, or maxDaysPerYear limit for unpaid leave
        if ("Y".equalsIgnoreCase(leaveType.getIsPaid())) {
            if (balance.getBalanceDays().compareTo(totalDays) < 0) {
                throw new RuntimeException("Insufficient leave balance. Remaining: " + balance.getBalanceDays() + ", Requested: " + totalDays);
            }
        } else if (leaveType.getMaxDaysPerYear() != null && leaveType.getMaxDaysPerYear().compareTo(BigDecimal.ZERO) > 0) {
            if (balance.getBalanceDays().compareTo(totalDays) < 0) {
                throw new RuntimeException("Requested days (" + totalDays + ") exceed available annual limit (" + balance.getBalanceDays() + ") for " + leaveType.getLeaveName() + ".");
            }
        }

        Integer maxDocNo = leaveApplyRepository.findMaxDocNo();
        int docNo = (maxDocNo != null) ? maxDocNo + 1 : 1001;

        TALeaveApply app = new TALeaveApply();
        app.setDocNo(docNo);
        app.setCntryCd(1);
        app.setEmpSeq(emp.getEmpSeq());
        app.setEmpNo(emp.getEmpNo());
        app.setLeaveType(leaveType);
        app.setFromDate(fromDate);
        app.setToDate(toDate);
        app.setTotalDays(totalDays);
        app.setIsHalfDay(req.getIsHalfDay() != null ? req.getIsHalfDay() : "N");
        app.setHalfDayPeriod(req.getHalfDayPeriod());
        app.setReason(req.getReason());
        app.setContactAddress(req.getContactAddress());
        app.setContactPhone(req.getContactPhone());
        app.setApprovalStatus("PENDING");
        app.setStatus("A");
        app.setCreBy(username);
        app.setCreDt(new Date());

        TALeaveApply savedApp = leaveApplyRepository.save(app);

        // Update pending balance
        balance.setPendingDays(balance.getPendingDays().add(totalDays));
        balance.setUpdBy(username);
        balance.setUpdDt(new Date());
        leaveBalanceRepository.save(balance);

        // Record initial action log
        TALeaveActionLog actionLog = new TALeaveActionLog();
        actionLog.setLeaveApply(savedApp);
        actionLog.setActionType("SUBMIT");
        actionLog.setActionBy(username);
        actionLog.setActionByName(emp.getEmpName());
        actionLog.setActionDate(new Date());
        actionLog.setComments("Leave applied by " + emp.getEmpName());
        leaveActionLogRepository.save(actionLog);

        return enrichLeaveApplication(savedApp);
    }

    // Process Leave Approval or Rejection
    public TALeaveApply processApproval(Integer leaveAppId, LeaveActionRequest req, String approverId, String approverName) {
        TALeaveApply app = leaveApplyRepository.findById(leaveAppId)
                .orElseThrow(() -> new RuntimeException("Leave application not found with ID: " + leaveAppId));

        if (!"PENDING".equalsIgnoreCase(app.getApprovalStatus())) {
            throw new RuntimeException("Leave application has already been processed with status: " + app.getApprovalStatus());
        }

        String action = req.getActionType() != null ? req.getActionType().toUpperCase() : "";
        Calendar cal = Calendar.getInstance();
        cal.setTime(app.getFromDate());
        int leaveYear = cal.get(Calendar.YEAR);

        TALeaveBalance balance = leaveBalanceRepository
                .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(app.getEmpSeq(), app.getLeaveType().getLeaveTypeId(), leaveYear, "A")
                .orElse(null);

        if ("APPROVE".equals(action)) {
            app.setApprovalStatus("APPROVED");
            if (balance != null) {
                BigDecimal newPending = balance.getPendingDays().subtract(app.getTotalDays());
                if (newPending.compareTo(BigDecimal.ZERO) < 0) {
                    newPending = BigDecimal.ZERO;
                }
                balance.setPendingDays(newPending);
                balance.setUsedDays(balance.getUsedDays().add(app.getTotalDays()));
                enforceKuwait90DayCapOnBalance(balance);
                balance.setUpdBy(approverId);
                balance.setUpdDt(new Date());
                leaveBalanceRepository.save(balance);
            }
        } else if ("REJECT".equals(action)) {
            app.setApprovalStatus("REJECTED");
            if (balance != null) {
                BigDecimal newPending = balance.getPendingDays().subtract(app.getTotalDays());
                if (newPending.compareTo(BigDecimal.ZERO) < 0) {
                    newPending = BigDecimal.ZERO;
                }
                balance.setPendingDays(newPending);
                enforceKuwait90DayCapOnBalance(balance);
                balance.setUpdBy(approverId);
                balance.setUpdDt(new Date());
                leaveBalanceRepository.save(balance);
            }
        } else {
            throw new RuntimeException("Invalid action type: " + action + ". Allowed values: APPROVE, REJECT");
        }

        app.setUpdBy(approverId);
        app.setUpdDt(new Date());
        TALeaveApply savedApp = leaveApplyRepository.save(app);

        // Record audit action log
        TALeaveActionLog actionLog = new TALeaveActionLog();
        actionLog.setLeaveApply(savedApp);
        actionLog.setActionType(action);
        actionLog.setActionBy(approverId);
        actionLog.setActionByName(approverName);
        actionLog.setActionDate(new Date());
        actionLog.setComments(req.getComments() != null && !req.getComments().trim().isEmpty() ? req.getComments().trim() : action + " by " + approverName);
        leaveActionLogRepository.save(actionLog);

        return enrichLeaveApplication(savedApp);
    }

    /**
     * Set Initial Employee Leave or Adjust Leave Balance:
     * Applies Kuwait Labour Law 90-day accumulation cap for Annual Leave.
     * Any leave above 90 days is ignored from usable balance and tracked in EXCESS_DAYS & ta_leave_accrual_log.
     */
    public TALeaveBalance saveOrUpdateBalance(LeaveBalanceRequest req, String username) {
        TAEmployee emp = employeeRepository.findByEmpNo(req.getEmpNo())
                .orElseThrow(() -> new RuntimeException("Employee not found: " + req.getEmpNo()));

        TALeaveType leaveType = leaveTypeRepository.findById(req.getLeaveTypeId())
                .orElseThrow(() -> new RuntimeException("Leave Type not found: " + req.getLeaveTypeId()));

        int year = (req.getLeaveYear() != null && req.getLeaveYear() > 0) ? req.getLeaveYear() : Calendar.getInstance().get(Calendar.YEAR);

        TALeaveBalance balance = leaveBalanceRepository
                .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(emp.getEmpSeq(), leaveType.getLeaveTypeId(), year, "A")
                .orElseGet(() -> {
                    TALeaveBalance nb = new TALeaveBalance();
                    nb.setCntryCd(1);
                    nb.setEmpSeq(emp.getEmpSeq());
                    nb.setEmpNo(emp.getEmpNo());
                    nb.setLeaveType(leaveType);
                    nb.setLeaveYear(year);
                    nb.setStatus("A");
                    nb.setPendingDays(BigDecimal.ZERO);
                    nb.setUsedDays(BigDecimal.ZERO);
                    nb.setExcessDays(BigDecimal.ZERO);
                    nb.setCreBy(username);
                    nb.setCreDt(new Date());
                    return nb;
                });

        BigDecimal balanceBefore = calculateAccumulatedPool(balance);

        if (req.getOpeningBalance() != null) balance.setOpeningBalance(req.getOpeningBalance());
        if (req.getEntitledDays() != null) balance.setEntitledDays(req.getEntitledDays());
        if (req.getAccruedDays() != null) balance.setAccruedDays(req.getAccruedDays());
        if (req.getUsedDays() != null) balance.setUsedDays(req.getUsedDays());

        String typeLabel = (req.getSetupType() != null && !req.getSetupType().trim().isEmpty())
                ? req.getSetupType().trim().toUpperCase()
                : "INITIAL_SETUP";

        // When setting initial balance, reset excess counter before calculating new excess
        if ("INITIAL_SETUP".equals(typeLabel)) {
            balance.setExcessDays(BigDecimal.ZERO);
        }

        BigDecimal requestedNet = calculateAccumulatedPool(balance);
        BigDecimal ignoredAbove90 = enforceKuwait90DayCapOnBalance(balance);
        BigDecimal balanceAfter = calculateAccumulatedPool(balance);

        balance.setUpdBy(username);
        balance.setUpdDt(new Date());
        TALeaveBalance saved = leaveBalanceRepository.save(balance);

        // Log initial setup or balance adjustment in ta_leave_accrual_log
        TALeaveAccrualLog log = new TALeaveAccrualLog();
        log.setEmpSeq(emp.getEmpSeq());
        log.setEmpNo(emp.getEmpNo());
        log.setEmpName(emp.getEmpName());
        log.setLeaveTypeId(leaveType.getLeaveTypeId());
        log.setLeaveCode(leaveType.getLeaveCode());
        log.setLeaveYear(year);
        log.setAccrualMonth(new SimpleDateFormat("yyyy-MM").format(new Date()));
        log.setAccrualType(typeLabel);
        log.setDaysAdded(requestedNet.max(BigDecimal.ZERO));
        log.setDaysCredited(balanceAfter.max(BigDecimal.ZERO));
        log.setDaysIgnoredAbove90(ignoredAbove90);
        log.setBalanceBefore(balanceBefore);
        log.setBalanceAfter(balanceAfter);
        log.setTotalExcessTracked(saved.getExcessDays());

        String defaultRemark = ignoredAbove90.compareTo(BigDecimal.ZERO) > 0
                ? ("Initial/Updated leave set (" + requestedNet + "d entered): capped at 90.00d per Kuwait Labour Law; " + ignoredAbove90 + "d ignored & tracked.")
                : ("Initial/Updated leave balance configured (" + balanceAfter + "d available).");
        log.setRemarks((req.getRemarks() != null && !req.getRemarks().trim().isEmpty())
                ? (req.getRemarks().trim() + (ignoredAbove90.compareTo(BigDecimal.ZERO) > 0 ? " [" + ignoredAbove90 + "d above 90-day cap ignored & tracked]" : ""))
                : defaultRemark);
        log.setCreBy(username);
        log.setCreDt(new Date());
        leaveAccrualLogRepository.save(log);

        return saved;
    }

    // Submit Leave Resumption
    public TALeaveApply submitResumption(Integer leaveAppId, com.attendance.dto.LeaveResumptionRequest req, String username, String empName) {
        TALeaveApply app = leaveApplyRepository.findById(leaveAppId)
                .orElseThrow(() -> new RuntimeException("Leave application not found: " + leaveAppId));

        if (!"APPROVED".equalsIgnoreCase(app.getApprovalStatus())) {
            throw new RuntimeException("Only APPROVED leave applications that have not yet resumed can submit a resumption request.");
        }
        if ("PENDING".equalsIgnoreCase(app.getResumptionStatus()) || "APPROVED".equalsIgnoreCase(app.getResumptionStatus())) {
            throw new RuntimeException("A resumption request is already " + app.getResumptionStatus() + " for this leave application.");
        }

        Date resumeDate = req.getResumptionDate() != null ? normalizeToMidnight(req.getResumptionDate()) : normalizeToMidnight(new Date());
        Date fromDate = normalizeToMidnight(app.getFromDate());

        if (resumeDate.before(fromDate)) {
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
            throw new RuntimeException("Resumption date (" + df.format(resumeDate) + ") cannot be earlier than the leave From Date (" + df.format(fromDate) + ").");
        }

        app.setResumptionDate(resumeDate);
        app.setResumptionRemarks(req.getRemarks());
        app.setResumptionStatus("PENDING");
        app.setUpdBy(username);
        app.setUpdDt(new Date());

        TALeaveApply saved = leaveApplyRepository.save(app);

        // Record action log
        TALeaveActionLog log = new TALeaveActionLog();
        log.setLeaveApply(saved);
        log.setActionType("RESUMPTION_SUBMIT");
        log.setActionBy(username);
        log.setActionByName(empName != null ? empName : username);
        log.setActionDate(new Date());
        log.setComments("Resumption submitted for " + new SimpleDateFormat("yyyy-MM-dd").format(resumeDate) + ". Remarks: " + (req.getRemarks() != null ? req.getRemarks() : "Duty resumed"));
        leaveActionLogRepository.save(log);

        return enrichLeaveApplication(saved);
    }

    // Process Resumption Approval / Rejection
    public TALeaveApply processResumptionApproval(Integer leaveAppId, com.attendance.dto.LeaveResumptionRequest req, String approverId, String approverName) {
        TALeaveApply app = leaveApplyRepository.findById(leaveAppId)
                .orElseThrow(() -> new RuntimeException("Leave application not found: " + leaveAppId));

        if (!"PENDING".equalsIgnoreCase(app.getResumptionStatus())) {
            throw new RuntimeException("Resumption is not in PENDING status.");
        }

        String action = (req.getAction() != null) ? req.getAction().toUpperCase() : "APPROVE";

        if ("APPROVE".equals(action)) {
            BigDecimal previouslyCharged = app.getActualDays() != null ? app.getActualDays() : app.getTotalDays();

            app.setResumptionStatus("APPROVED");
            app.setApprovalStatus("RESUMED");
            app.setResumptionApprovedBy(approverId);
            app.setResumptionApprovedDt(new Date());

            // Calculate actualDays accurately for early, on-time, or late return
            BigDecimal actualDays = req.getActualDays();
            if (actualDays == null && app.getResumptionDate() != null) {
                Date fromDate = normalizeToMidnight(app.getFromDate());
                Date toDate = normalizeToMidnight(app.getToDate());
                Date resumeDate = normalizeToMidnight(app.getResumptionDate());

                long daysDiff = Math.round((resumeDate.getTime() - fromDate.getTime()) / (double) (1000 * 60 * 60 * 24));
                if (resumeDate.before(toDate)) {
                    // Returned early before toDate: days actually on leave = days between fromDate and resumeDate
                    actualDays = BigDecimal.valueOf(Math.max(0, daysDiff));
                } else if (resumeDate.equals(toDate) || BigDecimal.valueOf(daysDiff).compareTo(app.getTotalDays()) == 0) {
                    // Returned on schedule (on toDate or the day immediately after toDate)
                    actualDays = app.getTotalDays();
                } else {
                    // Returned late after scheduled return date
                    actualDays = BigDecimal.valueOf(Math.max(app.getTotalDays().longValue(), daysDiff));
                }
            } else if (actualDays == null) {
                actualDays = app.getTotalDays();
            }

            app.setActualDays(actualDays);

            // Adjust usedDays if actualDays differs from previouslyCharged (early return refunds; late return deducts)
            BigDecimal delta = actualDays.subtract(previouslyCharged);
            if (delta.compareTo(BigDecimal.ZERO) != 0) {
                Calendar cal = Calendar.getInstance();
                cal.setTime(app.getFromDate());
                int leaveYear = cal.get(Calendar.YEAR);

                TALeaveBalance balance = leaveBalanceRepository
                        .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(app.getEmpSeq(), app.getLeaveType().getLeaveTypeId(), leaveYear, "A")
                        .orElse(null);

                if (balance != null) {
                    BigDecimal updatedUsed = balance.getUsedDays().add(delta);
                    if (updatedUsed.compareTo(BigDecimal.ZERO) < 0) updatedUsed = BigDecimal.ZERO;
                    balance.setUsedDays(updatedUsed);
                    enforceKuwait90DayCapOnBalance(balance);
                    balance.setUpdBy(approverId);
                    balance.setUpdDt(new Date());
                    leaveBalanceRepository.save(balance);
                }
            }
        } else {
            app.setResumptionStatus("REJECTED");
        }

        app.setUpdBy(approverId);
        app.setUpdDt(new Date());
        TALeaveApply saved = leaveApplyRepository.save(app);

        // Audit log
        TALeaveActionLog log = new TALeaveActionLog();
        log.setLeaveApply(saved);
        log.setActionType("RESUMPTION_" + action);
        log.setActionBy(approverId);
        log.setActionByName(approverName);
        log.setActionDate(new Date());
        log.setComments(action + " resumption by " + approverName + (req.getRemarks() != null ? " - " + req.getRemarks() : ""));
        leaveActionLogRepository.save(log);

        return enrichLeaveApplication(saved);
    }

    private TALeaveApply enrichLeaveApplication(TALeaveApply app) {
        if (app == null) return null;
        return enrichLeaveApplications(Collections.singletonList(app)).get(0);
    }

    private List<TALeaveApply> enrichLeaveApplications(List<TALeaveApply> apps) {
        if (apps == null || apps.isEmpty()) return apps;
        Map<String, TAEmployee> empCache = new HashMap<>();
        Map<Integer, String> deptCache = new HashMap<>();
        for (TADepartment d : departmentRepository.findAll()) {
            deptCache.put(d.getDeptCode(), d.getDeptName());
        }
        for (TALeaveApply app : apps) {
            if (app.getEmpNo() != null) {
                TAEmployee emp = empCache.computeIfAbsent(app.getEmpNo(), k -> employeeRepository.findByEmpNo(k).orElse(null));
                if (emp != null) {
                    app.setEmpName(emp.getEmpName());
                    if (emp.getDeptCode() != null) {
                        app.setDeptName(deptCache.getOrDefault(emp.getDeptCode(), "Dept " + emp.getDeptCode()));
                    }
                }
            }
        }
        return apps;
    }

    // Get Pending Approvals for Manager/Admin Inbox
    public List<TALeaveApply> getPendingApprovals() {
        return enrichLeaveApplications(leaveApplyRepository.findByApprovalStatusOrderByFromDateDesc("PENDING"));
    }

    // Get Pending Resumptions for Manager/Admin Inbox
    public List<TALeaveApply> getPendingResumptions() {
        return enrichLeaveApplications(leaveApplyRepository.findByResumptionStatusOrderByResumptionDateDesc("PENDING"));
    }

    // Get Applications for an Employee
    public List<TALeaveApply> getEmployeeApplications(String empNo) {
        return enrichLeaveApplications(leaveApplyRepository.findByEmpNoOrderByFromDateDesc(empNo));
    }

    // Get Single Application with Details
    public TALeaveApply getLeaveApplication(Integer leaveAppId) {
        TALeaveApply app = leaveApplyRepository.findById(leaveAppId)
                .orElseThrow(() -> new RuntimeException("Leave application not found: " + leaveAppId));
        return enrichLeaveApplication(app);
    }

    // Get Action Logs for Application
    public List<TALeaveActionLog> getActionLogs(Integer leaveAppId) {
        return leaveActionLogRepository.findByLeaveApply_LeaveAppIdOrderByActionDateAsc(leaveAppId);
    }
}
