package com.attendance.service;

import com.attendance.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import com.attendance.dto.LeaveActionRequest;
import com.attendance.dto.LeaveApplyRequest;
import com.attendance.dto.LeaveBalanceRequest;
import com.attendance.entity.*;
import com.attendance.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.YearMonth;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.regex.Pattern;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class LeaveService {
    @Autowired
    private ManualAudit audit;

    public static final BigDecimal KUWAIT_MAX_ACCUMULATION_DAYS = new BigDecimal("90.00");
    private static final Pattern ACCRUAL_MONTH = Pattern.compile("(?!0000)[0-9]{4}-(0[1-9]|1[0-2])");
    private static final ZoneId KUWAIT = ZoneId.of("Asia/Kuwait");
    static final String LEAVE_PARAMETER_TYPE = "LVTY";
    private static final Set<String> FIXED_YEARLY_LEAVE_CODES = Set.of("SICK", "CASUAL", "HAJJ", "MATERNITY", "UNPAID");

    @Autowired
    private TALeaveTypeRepository leaveTypeRepository;

    @Autowired
    private TAParameterRepository parameterRepository;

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
    private LeaveWorkflowService workflow;
    @Autowired
    private HolidayService holidays;
    @Autowired
    private LeaveBalanceHistory balanceHistory;
    @Autowired
    private LeaveRequestDetailsService requestDetails;

    @Autowired
    private JdbcTemplate jdbc;
    @Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;
    @Value("${leave.accrual.monthly-cron:-}")
    private String monthlyCron;
    @Value("${leave.accrual.daily-cron:-}")
    private String dailyCron;

    public record AutomaticAccrualRun(Instant completedAt, String accrualMonth, int processedEmployees) {}
    public record AccrualSchedule(String monthlyCron, String dailyCron, Instant nextRun, AutomaticAccrualRun lastRun) {}

    @Scheduled(cron = "${leave.accrual.monthly-cron:-}", zone = "Asia/Kuwait")
    @Scheduled(cron = "${leave.accrual.daily-cron:-}", zone = "Asia/Kuwait")
    public void scheduledMonthlyLeaveAccrual() {
        var result = runMonthlyLeaveAccrual("SYSTEM_AUTO", null);
        if (!Boolean.TRUE.equals(result.get("configurationRequired"))) {
            jdbc.update("""
                    INSERT INTO ta_leave_accrual_schedule (schedule_id, completed_at_utc, accrual_month, processed_employees)
                    VALUES (1, UTC_TIMESTAMP(6), ?, ?) AS completed
                    ON DUPLICATE KEY UPDATE completed_at_utc = completed.completed_at_utc,
                        accrual_month = completed.accrual_month, processed_employees = completed.processed_employees
                    """, result.get("accrualMonth"), result.get("processedEmployees"));
        }
    }

    @Transactional(readOnly = true)
    public AccrualSchedule accrualSchedule() {
        ZonedDateTime now = ZonedDateTime.now(KUWAIT);
        Instant next = java.util.stream.Stream.of(monthlyCron, dailyCron)
                .filter(cron -> !"-".equals(cron))
                .map(cron -> CronExpression.parse(cron).next(now))
                .filter(Objects::nonNull)
                .map(ZonedDateTime::toInstant)
                .min(Instant::compareTo).orElse(null);
        var last = jdbc.query("""
                SELECT completed_at_utc, accrual_month, processed_employees
                FROM ta_leave_accrual_schedule WHERE schedule_id = 1
                """, rs -> rs.next() ? new AutomaticAccrualRun(
                rs.getObject(1, LocalDateTime.class).toInstant(ZoneOffset.UTC), rs.getString(2), rs.getInt(3)) : null);
        return new AccrualSchedule(monthlyCron, dailyCron, next, last);
    }

    /**
     * Unified helper to fetch or initialize an employee's leave balance for a given year,
     * carrying forward any positive remaining balance from the prior year as openingBalance.
     */
    private TALeaveBalance getOrCreateEmployeeBalance(TAEmployee emp, TALeaveType leaveType, int year, String username) {
        return leaveBalanceRepository
                .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(emp.getEmpSeq(), leaveType.getLeaveTypeId(), year, "A")
                .orElseGet(() -> {
                    boolean annual = "ANNUAL".equalsIgnoreCase(leaveType.getLeaveCode());
                    BigDecimal carryForward = annual ? leaveBalanceRepository
                            .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(
                                    emp.getEmpSeq(), leaveType.getLeaveTypeId(), year - 1, "A")
                            .map(previous -> previous.getBalanceDays().max(BigDecimal.ZERO)).orElse(BigDecimal.ZERO)
                            : BigDecimal.ZERO;

                    TALeaveBalance nb = new TALeaveBalance();
                    nb.setCntryCd(1);
                    nb.setEmpSeq(emp.getEmpSeq());
                    nb.setEmpNo(emp.getEmpNo());
                    nb.setLeaveType(leaveType);
                    nb.setLeaveYear(year);
                    nb.setAutoCarry(annual);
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

    // Propagate only through system-generated openings. A manual or imported opening is a boundary.
    private void reconcileFollowingYears(TALeaveBalance source, String actor) {
        if (!source.usesAnnualAccrual() || source.getLeaveYear() == null) return;
        while (source.getLeaveYear() < 9999) {
            var next = leaveBalanceRepository.findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(
                    source.getEmpSeq(), source.getLeaveTypeId(), source.getLeaveYear() + 1, "A").orElse(null);
            if (next == null || !next.isAutoCarry()) break;
            BigDecimal opening = source.getBalanceDays().max(BigDecimal.ZERO);
            if (opening.compareTo(next.getOpeningBalance()) == 0) break;
            updateCarriedOpening(next, opening, actor, "Opening balance reconciled with " + source.getLeaveYear() + " closing balance");
            source = next;
        }
    }

    void updateCarriedOpening(TALeaveBalance next, BigDecimal opening, String actor, String reason) {
        if (!next.isAutoCarry() || !next.usesAnnualAccrual()) throw new IllegalStateException("Protected opening");
        var original = audit.before(ManualAudit.RecordType.LEAVE_BALANCE, next.getBalanceId());
        var before = next.accumulatedDays();
        next.setOpeningBalance(opening);
        var requested = next.accumulatedDays();
        var ignored = enforceKuwait90DayCapOnBalance(next);
        next.setUpdBy(actor);
        next.setUpdDt(new Date());
        leaveBalanceRepository.save(next);
        writeSetupLog(next, "CARRY_FORWARD", before, requested, ignored, actor, reason);
        audit.savedWithReason(ManualAudit.RecordType.LEAVE_BALANCE, original, reason, next.getBalanceId());
    }

    /**
     * Kuwait Labour Law Monthly Leave Accrual:
     * Posts the configured monthly rate to eligible employees' Annual Leave balances.
     * Caps total usable accumulation at 90 days; any leave above 90 days is ignored from usable balance
     * and tracked in EXCESS_DAYS and ta_leave_accrual_log.
     */
    public Map<String, Object> runMonthlyLeaveAccrual(String username, String targetMonthOpt) {
        YearMonth thisMonth = YearMonth.now(KUWAIT);
        YearMonth targetMonth = targetMonthOpt == null || targetMonthOpt.isBlank()
                ? thisMonth : parseAccrualMonth(targetMonthOpt.trim());
        if (targetMonth.isAfter(thisMonth)) {
            throw new IllegalArgumentException("Choose the current month or a past month.");
        }
        String currentMonth = targetMonth.toString();
        int currentYear = targetMonth.getYear();

        // Take the same database lock for scheduled and manual runs before reading accrual history.
        Optional<TALeaveType> annualTypeOpt = leaveTypeRepository
                .findFirstByLeaveCodeIgnoreCaseAndStatusOrderByLeaveTypeIdAsc("ANNUAL", "A");
        if (annualTypeOpt.isEmpty()) {
            return Map.of("processedEmployees", 0, "configurationRequired", true,
                    "message", "Configure an active annual leave type before running accrual.");
        }

        TALeaveType annualType = annualTypeOpt.get();
        BigDecimal monthlyDays = monthlyAccrualDays(annualType);
        Set<Integer> creditedEmployees = leaveAccrualLogRepository
                .findEmployeesCreditedForMonth(annualType.getLeaveTypeId(), currentMonth);
        List<TAEmployee> activeEmployees = employeeRepository.findByStatus("A");

        int processedCount = 0;
        int cappedCount = 0;
        int skippedAlreadyAccrued = 0;
        var firstDay = targetMonth.atDay(1);
        var lastDay = targetMonth.atEndOfMonth();

        for (TAEmployee emp : activeEmployees) {
            if ((emp.getDoj() != null && HolidayService.calendarDate(emp.getDoj()).isAfter(lastDay))
                    || (emp.getTerminateDate() != null && HolidayService.calendarDate(emp.getTerminateDate()).isBefore(firstDay))) {
                continue;
            }
            if (creditedEmployees.contains(emp.getEmpSeq())) {
                skippedAlreadyAccrued++;
                continue;
            }

            workflow.lockEmployee(emp.getEmpSeq());
            TALeaveBalance bal = getOrCreateEmployeeBalance(emp, annualType, currentYear, username);

            String lastAccrualMonth = bal.getLastAccrualMonth();
            if (currentMonth.equals(lastAccrualMonth)) {
                skippedAlreadyAccrued++;
                continue;
            }

            BigDecimal balanceBefore = bal.accumulatedDays();
            BigDecimal currentAccrued = bal.getAccruedDays() != null ? bal.getAccruedDays() : BigDecimal.ZERO;
            bal.setAccruedDays(currentAccrued.add(monthlyDays));
            if (lastAccrualMonth == null || !ACCRUAL_MONTH.matcher(lastAccrualMonth).matches()
                    || lastAccrualMonth.compareTo(currentMonth) < 0) {
                bal.setLastAccrualMonth(currentMonth);
            }

            // Enforce 90-day Kuwait Labour Law Cap
            BigDecimal ignoredAbove90 = enforceKuwait90DayCapOnBalance(bal);
            BigDecimal daysCredited = monthlyDays.subtract(ignoredAbove90);
            if (daysCredited.compareTo(BigDecimal.ZERO) < 0) {
                daysCredited = BigDecimal.ZERO;
            }
            if (ignoredAbove90.compareTo(BigDecimal.ZERO) > 0) {
                cappedCount++;
            }

            BigDecimal balanceAfter = bal.accumulatedDays();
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
            log.setDaysAdded(monthlyDays);
            log.setDaysCredited(daysCredited);
            log.setDaysIgnoredAbove90(ignoredAbove90);
            log.setBalanceBefore(balanceBefore);
            log.setBalanceAfter(balanceAfter);
            log.setTotalExcessTracked(savedBal.getExcessDays());
            if (ignoredAbove90.compareTo(BigDecimal.ZERO) > 0) {
                log.setRemarks("Monthly accrual (" + currentMonth + "): " + daysCredited + "d credited, " +
                        ignoredAbove90 + "d ignored above 90-day Kuwait Labour Law limit.");
            } else {
                log.setRemarks("Monthly accrual for " + currentMonth + ": " + daysCredited + " days credited.");
            }
            log.setCreBy(username);
            log.setCreDt(new Date());
            leaveAccrualLogRepository.save(log);

            reconcileFollowingYears(savedBal, username);
            processedCount++;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accrualMonth", currentMonth);
        result.put("processedEmployees", processedCount);
        result.put("cappedAt90Count", cappedCount);
        result.put("skippedAlreadyAccrued", skippedAlreadyAccrued);
        result.put("message", processedCount > 0
                ? ("Monthly accrual (" + monthlyDays.stripTrailingZeros().toPlainString() + " days) completed for "
                   + processedCount + " employee(s) for " + currentMonth +
                   (cappedCount > 0 ? " (" + cappedCount + " capped at 90 days; excess tracked)." : "."))
                : ("No new accrual credits were needed for " + currentMonth + "."));
        return result;
    }

    public BigDecimal updateAnnualAccrualRate(BigDecimal days) {
        if (days == null || days.signum() <= 0 || days.compareTo(KUWAIT_MAX_ACCUMULATION_DAYS) > 0
                || days.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Enter monthly accrual days between 0.01 and 90 with up to two decimals.");
        }
        TALeaveType annual = leaveTypeRepository.findFirstByLeaveCodeIgnoreCaseAndStatusOrderByLeaveTypeIdAsc("ANNUAL", "A")
                .orElseThrow(() -> new IllegalArgumentException("Configure an active annual leave type before running accrual."));
        BigDecimal previous = monthlyAccrualDays(annual);
        BigDecimal rate = days.setScale(2);
        if (previous.compareTo(rate) != 0) {
            if (legacyReadOnly) {
                jdbc.update("""
                        INSERT INTO ta_portal_leave_accrual_rate (leave_type_id, monthly_accrual_days)
                        VALUES (?, ?) AS new_rate
                        ON DUPLICATE KEY UPDATE monthly_accrual_days = new_rate.monthly_accrual_days
                        """, annual.getLeaveTypeId(), rate);
            } else {
                annual.setMonthlyAccrualDays(rate);
            }
            audit.record("LEAVE_ACCRUAL_RATE", annual.getLeaveTypeId().toString(), "UPDATE",
                    Map.of("monthlyAccrualDays", previous), Map.of("monthlyAccrualDays", rate), null);
        }
        return rate;
    }

    private BigDecimal monthlyAccrualDays(TALeaveType type) {
        if (!legacyReadOnly) return type.getMonthlyAccrualDays();
        return jdbc.query("""
                SELECT monthly_accrual_days FROM ta_portal_leave_accrual_rate WHERE leave_type_id = ?
                """, rs -> rs.next() ? rs.getBigDecimal(1) : type.getMonthlyAccrualDays(), type.getLeaveTypeId());
    }

    private YearMonth parseAccrualMonth(String value) {
        if (!ACCRUAL_MONTH.matcher(value).matches()) {
            throw new IllegalArgumentException("Enter the accrual month in YYYY-MM format.");
        }
        return YearMonth.parse(value);
    }

    /**
     * Enforces Kuwait Labour Law 90-day maximum leave accumulation on Annual Leave.
     * Caps the earned annual pool (opening + accrued - used) at 90.00 days
     * so that pending requests or subsequent rejections never push usable balance above 90 days.
     */
    private BigDecimal enforceKuwait90DayCapOnBalance(TALeaveBalance bal) {
        if (!bal.usesAnnualAccrual()) {
            return BigDecimal.ZERO;
        }

        BigDecimal opening = bal.getOpeningBalance() != null ? bal.getOpeningBalance() : BigDecimal.ZERO;
        BigDecimal accrued = bal.getAccruedDays() != null ? bal.getAccruedDays() : BigDecimal.ZERO;
        BigDecimal rawAccumulated = bal.accumulatedDays();
        if (rawAccumulated.compareTo(KUWAIT_MAX_ACCUMULATION_DAYS) <= 0) {
            return BigDecimal.ZERO;
        }

        BigDecimal excessNow = rawAccumulated.subtract(KUWAIT_MAX_ACCUMULATION_DAYS);
        BigDecimal remainingToTrim = excessNow;

        // Trim earned days first, then opening balance.
        if (accrued.compareTo(remainingToTrim) >= 0) {
            bal.setAccruedDays(accrued.subtract(remainingToTrim));
            remainingToTrim = BigDecimal.ZERO;
        } else {
            remainingToTrim = remainingToTrim.subtract(accrued);
            bal.setAccruedDays(BigDecimal.ZERO);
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

    // Get Accrual & >90 Days Cap Logs
    public List<TALeaveAccrualLog> getAccrualLogs(String empNo, Integer year) {
        if (year != null) {
            return leaveAccrualLogRepository.findByEmpNoAndLeaveYearOrderByCreDtDescAccrualIdDesc(empNo, year);
        }
        if (empNo != null && !empNo.trim().isEmpty()) {
            return leaveAccrualLogRepository.findByEmpNoOrderByCreDtDesc(empNo.trim());
        }
        return leaveAccrualLogRepository.findTop100ByOrderByCreDtDesc();
    }

    // Get Active Leave Types
    public List<TALeaveType> getActiveLeaveTypes() {
        var types = leaveTypeRepository.findByStatus("A");
        if (legacyReadOnly) {
            types.stream().filter(type -> "ANNUAL".equalsIgnoreCase(type.getLeaveCode()))
                    .forEach(type -> type.setMonthlyAccrualDays(monthlyAccrualDays(type)));
        }
        return types;
    }

    public record ApplicationLeaveType(Integer leaveTypeId, String leaveCode, String leaveName, String leaveNameAr,
                                       String allowHalfDay, String isPaid, BigDecimal maxDaysPerYear) {}

    @Transactional(readOnly = true)
    public List<ApplicationLeaveType> getApplicationLeaveTypes() {
        List<TALeaveType> activeTypes = getActiveLeaveTypes();
        if (!parameterRepository.existsById(new TAParameterId(1, LEAVE_PARAMETER_TYPE, "999"))) {
            return activeTypes.stream().map(type -> applicationType(type, null)).toList();
        }
        Map<String, TALeaveType> typesByCode = new HashMap<>();
        activeTypes.stream().filter(type -> Integer.valueOf(1).equals(type.getCntryCd()))
                .sorted(Comparator.comparing(TALeaveType::getLeaveTypeId))
                .forEach(type -> typesByCode.putIfAbsent(normalizedCode(type.getLeaveCode()), type));
        List<ApplicationLeaveType> options = new ArrayList<>();
        for (TAParameter parameter : parameterRepository.findByIdCntryCdAndIdRecdIdAndStatusOrderByIdParmCd(
                1, LEAVE_PARAMETER_TYPE, "A")) {
            if ("999".equals(parameter.getParmCd())) continue;
            TALeaveType type = typesByCode.remove(normalizedCode(parameter.getString1()));
            if (type != null) options.add(applicationType(type, parameter));
        }
        return options;
    }

    private static ApplicationLeaveType applicationType(TALeaveType type, TAParameter parameter) {
        String name = parameter == null ? null : parameter.getLngDesc();
        String arabicName = parameter == null ? null : parameter.getLngDesc1();
        return new ApplicationLeaveType(type.getLeaveTypeId(), type.getLeaveCode(),
                name == null || name.isBlank() ? type.getLeaveName() : name,
                arabicName == null || arabicName.isBlank() ? type.getLeaveNameAr() : arabicName,
                type.getAllowHalfDay(), type.getIsPaid(), type.getMaxDaysPerYear());
    }

    private static String normalizedCode(String code) {
        return code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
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
        return java.sql.Date.valueOf(HolidayService.calendarDate(d));
    }

    // Apply for Leave
    public TALeaveApply applyLeave(LeaveApplyRequest req, String username) {
        return applyLeave(req, username, null);
    }

    public TALeaveApply applyLeave(LeaveApplyRequest req, String username, MultipartFile attachment) {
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
        if (HolidayService.calendarDate(fromDate).getYear() != HolidayService.calendarDate(toDate).getYear()) {
            throw new IllegalArgumentException(
                    "A leave request cannot span two calendar years. Submit one request for each year.");
        }

        // Recalculate totalDays on server to prevent negative or tampered values
        var from = HolidayService.calendarDate(fromDate);
        var to = HolidayService.calendarDate(toDate);
        boolean halfDay = "Y".equalsIgnoreCase(req.getIsHalfDay());
        if (halfDay && !from.equals(to)) {
            throw new IllegalArgumentException("A half-day leave request must start and end on the same date.");
        }
        long chargeableDays = holidays.chargeableDays(from, to);
        if (chargeableDays == 0) {
            throw new IllegalArgumentException("The selected dates contain only Fridays or registered holidays.");
        }
        BigDecimal totalDays = halfDay
                ? new BigDecimal("0.50")
                : BigDecimal.valueOf(chargeableDays);
        long fridays = halfDay ? 0 : HolidayService.fridaysBetween(from, to);
        BigDecimal reservedDays = totalDays.add(BigDecimal.valueOf(fridays));

        TAEmployee emp = employeeRepository.findByEmpNo(req.getEmpNo().trim())
                .orElseThrow(() -> new RuntimeException("Employee not found: " + req.getEmpNo()));
        workflow.lockEmployee(emp.getEmpSeq());

        TALeaveType leaveType = leaveTypeRepository.findById(req.getLeaveTypeId())
                .orElseThrow(() -> new RuntimeException("Invalid Leave Type ID: " + req.getLeaveTypeId()));
        if (getApplicationLeaveTypes().stream().noneMatch(type -> type.leaveTypeId().equals(req.getLeaveTypeId()))) {
            throw new IllegalArgumentException("Select an active leave type.");
        }
        if (halfDay && "N".equalsIgnoreCase(leaveType.getAllowHalfDay())) {
            throw new IllegalArgumentException("The selected leave type does not allow half-day requests.");
        }
        String halfDayPeriod = normalizedCode(req.getHalfDayPeriod());
        if (halfDay && !Set.of("AM", "PM").contains(halfDayPeriod)) {
            throw new IllegalArgumentException("Select morning or afternoon for a half-day request.");
        }
        String leaveCode = normalizedCode(leaveType.getLeaveCode());
        if ("HAJJ".equals(leaveCode) &&
                leaveApplyRepository.existsByEmpSeqAndLeaveType_LeaveCodeIgnoreCaseAndStatusAndApprovalStatusIn(
                        emp.getEmpSeq(), leaveCode, "A", List.of("PENDING", "APPROVED", "RESUMED"))) {
            throw new IllegalArgumentException("Hajj Leave is available once in service.");
        }
        if (req.getExtensionOf() != null) {
            var original = leaveApplyRepository.findById(req.getExtensionOf())
                    .filter(app -> emp.getEmpSeq().equals(app.getEmpSeq()) && "A".equals(app.getStatus())
                            && "APPROVED".equals(app.getApprovalStatus())
                            && app.getLeaveType().getLeaveTypeId().equals(leaveType.getLeaveTypeId())
                            && from.isAfter(HolidayService.calendarDate(app.getToDate())));
            if (original.isEmpty()) {
                throw new IllegalArgumentException("Select an approved leave of the same type that ends before the extension.");
            }
        }

        // Check for overlapping PENDING, APPROVED, or RESUMED leave applications
        List<TALeaveApply> overlapping = leaveApplyRepository.findOverlappingActiveLeaves(emp.getEmpNo(), fromDate, toDate);
        if (!overlapping.isEmpty()) {
            TALeaveApply existing = overlapping.get(0);
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
            throw new RuntimeException("Leave dates overlap with existing application #" + existing.getDocNo() +
                    " (" + df.format(existing.getFromDate()) + " to " + df.format(existing.getToDate()) + ", Status: " + existing.getApprovalStatus() + ").");
        }

        // Calculate leave year
        int leaveYear = from.getYear();

        // Fetch or initialize balance
        TALeaveBalance balance = getOrCreateEmployeeBalance(emp, leaveType, leaveYear, username);

        // Validate remaining balance for paid leave, or maxDaysPerYear limit for unpaid leave
        BigDecimal yearlyLimit = leaveType.getMaxDaysPerYear();
        if (FIXED_YEARLY_LEAVE_CODES.contains(leaveCode) && yearlyLimit != null && yearlyLimit.signum() > 0) {
            BigDecimal remaining = yearlyLimit.subtract(Objects.requireNonNullElse(balance.getUsedDays(), BigDecimal.ZERO))
                    .subtract(Objects.requireNonNullElse(balance.getPendingDays(), BigDecimal.ZERO));
            if (remaining.compareTo(reservedDays) < 0) {
                throw new IllegalArgumentException("Requested days exceed the annual limit for this leave type.");
            }
        } else if ("Y".equalsIgnoreCase(leaveType.getIsPaid())) {
            if (balance.getBalanceDays().compareTo(reservedDays) < 0) {
                throw new RuntimeException("Insufficient leave balance. Remaining: " + balance.getBalanceDays() + ", Requested: " + reservedDays);
            }
        } else if (leaveType.getMaxDaysPerYear() != null && leaveType.getMaxDaysPerYear().compareTo(BigDecimal.ZERO) > 0) {
            if (balance.getBalanceDays().compareTo(reservedDays) < 0) {
                throw new RuntimeException("Requested days (" + reservedDays + ") exceed available annual limit (" + balance.getBalanceDays() + ") for " + leaveType.getLeaveName() + ".");
            }
        }

        Integer maxDocNo = leaveApplyRepository.lockMaxDocNo();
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
        app.setIsHalfDay(halfDay ? "Y" : "N");
        app.setHalfDayPeriod(halfDay ? halfDayPeriod : null);
        app.setReason(LeaveRequestDetailsService.limited(req.getReason(), 500));
        app.setContactAddress(LeaveRequestDetailsService.limited(req.getContactAddress(), 300));
        app.setContactPhone(LeaveRequestDetailsService.limited(req.getContactPhone(), 20));
        app.setApprovalStatus("PENDING");
        app.setStatus("A");
        app.setCreBy(username);
        app.setCreDt(new Date());

        TALeaveApply savedApp = leaveApplyRepository.saveAndFlush(app);
        requestDetails.save(savedApp, req, emp.getDeptCode(), attachment);
        workflow.start(savedApp, LeaveWorkflowService.Type.LEAVE);

        // Update pending balance
        var before = LeaveBalanceHistory.snapshot(balance);
        balance.setPendingDays(balance.getPendingDays().add(reservedDays));
        balance.setUpdBy(username);
        balance.setUpdDt(new Date());
        leaveBalanceRepository.save(balance);

        reconcileFollowingYears(balance, username);
        balanceHistory.record(savedApp, "RESERVED", fridays, 0, before, balance, username);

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

    // Employee withdraws their own request while it is still waiting for a decision
    public TALeaveApply cancelOwnPending(Integer leaveAppId, UserPrincipal user) {
        TALeaveApply found = leaveApplyRepository.findForDecision(leaveAppId)
                .orElseThrow(() -> new IllegalArgumentException("Leave application not found with ID: " + leaveAppId));
        if (user == null || user.getEmpNo() == null || !user.getEmpNo().equalsIgnoreCase(found.getEmpNo())) {
            throw new AccessDeniedException("You can only cancel your own leave applications.");
        }
        workflow.lockEmployee(found.getEmpSeq());
        // Re-read under the employee lock so a concurrent approval cannot be overwritten.
        final TALeaveApply app = leaveApplyRepository.findForDecision(leaveAppId).orElseThrow();
        if (!"PENDING".equalsIgnoreCase(app.getApprovalStatus())) {
            throw new IllegalArgumentException("Only pending leave applications can be cancelled. Current status: " + app.getApprovalStatus());
        }
        workflow.cancelPending(leaveAppId, LeaveWorkflowService.Type.LEAVE);
        long heldFridays = balanceHistory.heldFridays(leaveAppId);
        BigDecimal reservedDays = app.getTotalDays().add(BigDecimal.valueOf(heldFridays));

        int leaveYear = HolidayService.calendarDate(app.getFromDate()).getYear();
        leaveBalanceRepository
                .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(app.getEmpSeq(), app.getLeaveType().getLeaveTypeId(), leaveYear, "A")
                .ifPresent(balance -> {
                    var before = LeaveBalanceHistory.snapshot(balance);
                    BigDecimal pending = balance.getPendingDays().subtract(reservedDays);
                    balance.setPendingDays(pending.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : pending);
                    balance.setUpdBy(user.getUsername());
                    balance.setUpdDt(new Date());
                    leaveBalanceRepository.save(balance);
                    reconcileFollowingYears(balance, user.getUsername());
                    balanceHistory.record(app, "CANCELLED", heldFridays, 0, before, balance, user.getUsername());
                });

        app.setApprovalStatus("CANCELLED");
        app.setUpdBy(user.getUsername());
        app.setUpdDt(new Date());
        TALeaveApply saved = leaveApplyRepository.save(app);

        TALeaveActionLog actionLog = new TALeaveActionLog();
        actionLog.setLeaveApply(saved);
        actionLog.setActionType("CANCEL");
        actionLog.setActionBy(user.getUsername());
        actionLog.setActionByName(user.getName());
        actionLog.setActionDate(new Date());
        actionLog.setComments("Cancelled by the employee");
        leaveActionLogRepository.save(actionLog);
        return enrichLeaveApplication(saved);
    }

    // Process Leave Approval or Rejection
    public TALeaveApply processApproval(Integer leaveAppId, LeaveActionRequest req, UserPrincipal reviewer) {
        String approverId = reviewer.getUsername();
        String approverName = reviewer.getName() != null ? reviewer.getName() : approverId;
        TALeaveApply app = leaveApplyRepository.findForDecision(leaveAppId)
                .orElseThrow(() -> new RuntimeException("Leave application not found with ID: " + leaveAppId));

        if (!"PENDING".equalsIgnoreCase(app.getApprovalStatus())) {
            throw new RuntimeException("Leave application has already been processed with status: " + app.getApprovalStatus());
        }

        String action = req.getActionType() != null ? req.getActionType().toUpperCase() : "";
        workflow.lockEmployee(app.getEmpSeq());
        String comments = LeaveRequestDetailsService.limited(req.getComments(), 500);
        if (!workflow.decide(app, LeaveWorkflowService.Type.LEAVE, reviewer, action)) {
            logWorkflowApproval(app, "STEP_APPROVE", approverId, approverName, comments);
            return enrichLeaveApplication(app);
        }
        int leaveYear = HolidayService.calendarDate(app.getFromDate()).getYear();

        TALeaveBalance balance = leaveBalanceRepository
                .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(app.getEmpSeq(), app.getLeaveType().getLeaveTypeId(), leaveYear, "A")
                .orElse(null);

        long heldFridays = balanceHistory.heldFridays(leaveAppId);
        BigDecimal reservedDays = app.getTotalDays().add(BigDecimal.valueOf(heldFridays));
        var before = balance == null ? null : LeaveBalanceHistory.snapshot(balance);

        if ("APPROVE".equals(action)) {
            app.setApprovalStatus("APPROVED");
            if (balance != null) {
                BigDecimal newPending = balance.getPendingDays().subtract(reservedDays);
                if (newPending.compareTo(BigDecimal.ZERO) < 0) {
                    newPending = BigDecimal.ZERO;
                }
                balance.setPendingDays(newPending);
                balance.setUsedDays(balance.getUsedDays().add(reservedDays));
                enforceKuwait90DayCapOnBalance(balance);
                balance.setUpdBy(approverId);
                balance.setUpdDt(new Date());
                leaveBalanceRepository.save(balance);
            }
        } else if ("REJECT".equals(action) || "CANCEL".equals(action)) {
            app.setApprovalStatus("CANCEL".equals(action) ? "CANCELLED" : "REJECTED");
            if (balance != null) {
                BigDecimal newPending = balance.getPendingDays().subtract(reservedDays);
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
            throw new RuntimeException("Invalid action type: " + action + ". Allowed values: APPROVE, REJECT, CANCEL");
        }

        app.setUpdBy(approverId);
        app.setUpdDt(new Date());
        TALeaveApply savedApp = leaveApplyRepository.save(app);

        if (balance != null) {
            reconcileFollowingYears(balance, approverId);
            balanceHistory.record(savedApp, savedApp.getApprovalStatus(), heldFridays, 0, before, balance, approverId);
        }

        // Record audit action log
        TALeaveActionLog actionLog = new TALeaveActionLog();
        actionLog.setLeaveApply(savedApp);
        actionLog.setActionType(action);
        actionLog.setActionBy(approverId);
        actionLog.setActionByName(approverName);
        actionLog.setActionDate(new Date());
        actionLog.setComments(comments);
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

        int year = req.getLeaveYear() == null ? LocalDate.now(KUWAIT).getYear() : req.getLeaveYear();
        if (year < 1900 || year > 9999) throw new IllegalArgumentException("Invalid leave year.");
        workflow.lockEmployee(emp.getEmpSeq());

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

        if (req.getExpectedVersion() != null && req.getExpectedVersion() !=
                (balance.getBalanceId() == null ? -1L : balance.getVersion())) {
            throw new IllegalArgumentException("This balance has changed. Reopen it before saving.");
        }
        var before = audit.before(ManualAudit.RecordType.LEAVE_BALANCE, balance.getBalanceId());
        BigDecimal balanceBefore = balance.accumulatedDays();

        if (req.getOpeningBalance() != null) {
            if (req.getOpeningBalance().compareTo(balance.getOpeningBalance()) != 0) balance.setAutoCarry(false);
            balance.setOpeningBalance(req.getOpeningBalance());
        }
        if (req.getEntitledDays() != null) balance.setEntitledDays(req.getEntitledDays());
        if (req.getAccruedDays() != null) balance.setAccruedDays(req.getAccruedDays());
        if (req.getUsedDays() != null) balance.setUsedDays(req.getUsedDays());

        String typeLabel = (req.getSetupType() != null && !req.getSetupType().trim().isEmpty())
                ? req.getSetupType().trim().toUpperCase()
                : "INITIAL_SETUP";

        if (!Set.of("MANUAL_ADJUST", "INITIAL_SETUP").contains(typeLabel)) {
            throw new IllegalArgumentException("Invalid balance update mode.");
        }
        if (balance.getUsedDays().signum() < 0 || balance.getAccruedDays().signum() < 0) {
            throw new IllegalArgumentException("Accrued and used days cannot be negative.");
        }
        if (FIXED_YEARLY_LEAVE_CODES.contains(normalizedCode(leaveType.getLeaveCode()))) {
            balance.setEntitledDays(leaveType.getMaxDaysPerYear());
        }
        // When setting initial balance, reset excess counter before calculating new excess
        if ("INITIAL_SETUP".equals(typeLabel)) {
            balance.setExcessDays(BigDecimal.ZERO);
        }

        BigDecimal requestedNet = balance.accumulatedDays();
        BigDecimal ignoredAbove90 = enforceKuwait90DayCapOnBalance(balance);
        balance.setUpdBy(username);
        balance.setUpdDt(new Date());
        TALeaveBalance saved = leaveBalanceRepository.save(balance);

        writeSetupLog(saved, typeLabel, balanceBefore, requestedNet, ignoredAbove90, username, req.getRemarks());
        audit.savedWithReason(ManualAudit.RecordType.LEAVE_BALANCE, before, req.getRemarks(), saved.getBalanceId());
        reconcileFollowingYears(saved, username);
        return saved;
    }

    private void writeSetupLog(TALeaveBalance balance, String type, BigDecimal before, BigDecimal requested,
                               BigDecimal ignored, String actor, String reason) {
        TALeaveAccrualLog log = new TALeaveAccrualLog();
        log.setEmpSeq(balance.getEmpSeq());
        log.setEmpNo(balance.getEmpNo());
        employeeRepository.findByEmpNo(balance.getEmpNo()).ifPresent(e -> log.setEmpName(e.getEmpName()));
        log.setLeaveTypeId(balance.getLeaveTypeId());
        log.setLeaveCode(balance.getLeaveCode());
        log.setLeaveYear(balance.getLeaveYear());
        log.setAccrualMonth(YearMonth.now(KUWAIT).toString());
        log.setAccrualType(type);
        BigDecimal after = balance.accumulatedDays();
        log.setDaysAdded(requested.subtract(before));
        log.setDaysCredited(after.subtract(before));
        log.setDaysIgnoredAbove90(ignored);
        log.setBalanceBefore(before);
        log.setBalanceAfter(after);
        log.setTotalExcessTracked(balance.getExcessDays());
        log.setRemarks(reason == null || reason.isBlank() ? "Leave balance updated" : reason.trim());
        log.setCreBy(actor);
        log.setCreDt(new Date());
        leaveAccrualLogRepository.save(log);
    }

    private void validateReturn(TALeaveApply app, Date date) {
        if (date == null || HolidayService.calendarDate(date).isAfter(LocalDate.now(KUWAIT))) {
            throw new IllegalArgumentException("Resumption date cannot be in the future.");
        }
        var planned = HolidayService.calendarDate(app.getToDate());
        var through = HolidayService.calendarDate(date).minusDays(1);
        if (through.isAfter(planned) && !leaveApplyRepository.findOverlappingActiveLeaves(app.getEmpNo(),
                java.sql.Date.valueOf(planned.plusDays(1)), java.sql.Date.valueOf(through)).isEmpty()) {
            throw new IllegalArgumentException("The late return overlaps another leave request.");
        }
    }

    // Submit Leave Resumption
    public TALeaveApply submitResumption(Integer leaveAppId, com.attendance.dto.LeaveResumptionRequest req, String username, String empName) {
        TALeaveApply app = leaveApplyRepository.findForDecision(leaveAppId)
                .orElseThrow(() -> new RuntimeException("Leave application not found: " + leaveAppId));

        if (!"APPROVED".equalsIgnoreCase(app.getApprovalStatus())) {
            throw new RuntimeException("Only APPROVED leave applications that have not yet resumed can submit a resumption request.");
        }
        if ("PENDING".equalsIgnoreCase(app.getResumptionStatus()) || "APPROVED".equalsIgnoreCase(app.getResumptionStatus())) {
            throw new RuntimeException("A resumption request is already " + app.getResumptionStatus() + " for this leave application.");
        }
        workflow.lockEmployee(app.getEmpSeq());

        Date resumeDate = req.getResumptionDate() != null ? normalizeToMidnight(req.getResumptionDate()) : normalizeToMidnight(new Date());
        Date fromDate = normalizeToMidnight(app.getFromDate());

        if (resumeDate.before(fromDate)) {
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
            throw new RuntimeException("Resumption date (" + df.format(resumeDate) + ") cannot be earlier than the leave From Date (" + df.format(fromDate) + ").");
        }

        validateReturn(app, resumeDate);
        app.setResumptionDate(resumeDate);
        app.setResumptionRemarks(req.getRemarks());
        app.setResumptionStatus("PENDING");
        app.setUpdBy(username);
        app.setUpdDt(new Date());

        TALeaveApply saved = leaveApplyRepository.save(app);
        workflow.start(saved, LeaveWorkflowService.Type.RESUMPTION);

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
    public TALeaveApply processResumptionApproval(Integer leaveAppId, com.attendance.dto.LeaveResumptionRequest req, UserPrincipal reviewer) {
        String approverId = reviewer.getUsername();
        String approverName = reviewer.getName() != null ? reviewer.getName() : approverId;
        TALeaveApply app = leaveApplyRepository.findForDecision(leaveAppId)
                .orElseThrow(() -> new RuntimeException("Leave application not found: " + leaveAppId));

        if (!"PENDING".equalsIgnoreCase(app.getResumptionStatus())) {
            throw new RuntimeException("Resumption is not in PENDING status.");
        }

        String action = (req.getAction() != null) ? req.getAction().toUpperCase() : "APPROVE";
        workflow.lockEmployee(app.getEmpSeq());
        if ("APPROVE".equals(action)) validateReturn(app, app.getResumptionDate());
        String comments = LeaveRequestDetailsService.limited(req.getRemarks(), 500);
        if (!workflow.decide(app, LeaveWorkflowService.Type.RESUMPTION, reviewer, action)) {
            logWorkflowApproval(app, "RESUMPTION_STEP", approverId, approverName, comments);
            return enrichLeaveApplication(app);
        }

        if ("APPROVE".equals(action)) {
            long heldFridays = balanceHistory.heldFridays(leaveAppId);
            BigDecimal previouslyCharged = app.getActualDays() != null ? app.getActualDays()
                    : app.getTotalDays().add(BigDecimal.valueOf(heldFridays));

            app.setResumptionStatus("APPROVED");
            app.setApprovalStatus("RESUMED");
            app.setResumptionApprovedBy(approverId);
            app.setResumptionApprovedDt(new Date());

            // Derive the charge from the submitted return date, including when approved via the API.
            var from = HolidayService.calendarDate(app.getFromDate());
            var to = HolidayService.calendarDate(app.getToDate());
            var resume = HolidayService.calendarDate(app.getResumptionDate());
            var through = leaveThroughDate(to, resume, "Y".equalsIgnoreCase(app.getIsHalfDay()));
            BigDecimal actualDays = app.getTotalDays();
            if (through.isBefore(to)) {
                actualDays = BigDecimal.valueOf(holidays.chargeableDays(from, through)).min(actualDays);
            } else if (through.isAfter(to)) {
                var expected = HolidayService.adjacentWorkingDay(to, 1, Set.copyOf(holidays.dates()));
                actualDays = actualDays.add(BigDecimal.valueOf(holidays.chargeableDays(expected, through)));
            }

            app.setActualDays(actualDays);

            // Adjust usedDays if actualDays differs from previouslyCharged (early return refunds; late return deducts)
            BigDecimal delta = actualDays.subtract(previouslyCharged);
            int leaveYear = HolidayService.calendarDate(app.getFromDate()).getYear();

            TALeaveBalance balance = leaveBalanceRepository
                    .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(app.getEmpSeq(), app.getLeaveType().getLeaveTypeId(), leaveYear, "A")
                    .orElse(null);

            if (balance == null && heldFridays > 0) {
                throw new IllegalStateException("The original leave balance was not found.");
            }
            if (balance != null) {
                var beforeReturn = LeaveBalanceHistory.snapshot(balance);
                BigDecimal updatedUsed = balance.getUsedDays().add(delta);
                if (updatedUsed.compareTo(BigDecimal.ZERO) < 0) updatedUsed = BigDecimal.ZERO;
                balance.setUsedDays(updatedUsed);
                enforceKuwait90DayCapOnBalance(balance);
                balance.setUpdBy(approverId);
                balance.setUpdDt(new Date());
                leaveBalanceRepository.save(balance);
                long fridays = HolidayService.fridaysBetween(HolidayService.calendarDate(app.getFromDate()),
                        HolidayService.calendarDate(app.getToDate()));
                reconcileFollowingYears(balance, approverId);
                balanceHistory.record(app, "RESUMPTION_APPROVED", fridays, heldFridays, beforeReturn, balance, approverId);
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
        log.setComments(comments);
        leaveActionLogRepository.save(log);

        return enrichLeaveApplication(saved);
    }

    private void logWorkflowApproval(TALeaveApply app, String action, String userId, String name, String comments) {
        TALeaveActionLog log = new TALeaveActionLog();
        log.setLeaveApply(app);
        log.setActionType(action);
        log.setActionBy(userId);
        log.setActionByName(name);
        log.setActionDate(new Date());
        log.setComments(comments);
        leaveActionLogRepository.save(log);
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

    static LocalDate leaveThroughDate(LocalDate plannedEnd, LocalDate returnDate, boolean halfDay) {
        // A same-day return can follow a half-day leave. Full-day leave ends before the day of return.
        return halfDay && returnDate.equals(plannedEnd) ? plannedEnd : returnDate.minusDays(1);
    }

    // Get Pending Approvals for Manager/Admin Inbox
    public List<TALeaveApply> getPendingApprovals(UserPrincipal reviewer) {
        return enrichLeaveApplications(workflow.assignedTo(
                leaveApplyRepository.findByApprovalStatusOrderByFromDateDesc("PENDING"),
                LeaveWorkflowService.Type.LEAVE, reviewer));
    }

    // Get Pending Resumptions for Manager/Admin Inbox
    public List<TALeaveApply> getPendingResumptions(UserPrincipal reviewer) {
        return enrichLeaveApplications(workflow.assignedTo(
                leaveApplyRepository.findByResumptionStatusOrderByResumptionDateDesc("PENDING"),
                LeaveWorkflowService.Type.RESUMPTION, reviewer));
    }

    // Get Applications for an Employee
    public List<TALeaveApply> getEmployeeApplications(String empNo) {
        return enrichLeaveApplications(leaveApplyRepository.findByEmpNoOrderByFromDateDesc(empNo));
    }

    // Get Single Application with Details
    public TALeaveApply getLeaveApplication(Integer leaveAppId, UserPrincipal user) {
        TALeaveApply app = leaveApplyRepository.findById(leaveAppId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Leave application not found"));
        if (user == null || !user.canAccessEmployee(app.getEmpNo())) {
            throw new AccessDeniedException("Access denied to this leave application.");
        }
        return enrichLeaveApplication(app);
    }

    @Transactional(readOnly = true)
    public LeaveRequestDetailsService.Details getRequestDetails(int applicationId, UserPrincipal user) {
        TALeaveApply app = getLeaveApplication(applicationId, user);
        return requestDetails.details(app, summarizeRequest(app));
    }

    LeaveRequestDetailsService.RequestSummary summarizeRequest(TALeaveApply app) {
        LocalDate from = HolidayService.calendarDate(app.getFromDate());
        LocalDate to = HolidayService.calendarDate(app.getToDate());
        var holidayDates = Set.copyOf(holidays.dates());
        var counts = HolidayService.countLeaveDays(from, to, holidayDates);
        var type = app.getLeaveType();
        var balance = type == null ? null : leaveBalanceRepository
                .findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(app.getEmpSeq(),
                        type.getLeaveTypeId(), from.getYear(), "A").orElse(null);
        BigDecimal requested = app.getTotalDays();
        String paid = type == null ? "" : type.getIsPaid();
        return new LeaveRequestDetailsService.RequestSummary(app.getDocNo(), app.getLeaveName(),
                type == null ? null : type.getLeaveNameAr(), app.getApprovalStatus(), app.getReason(), from, to,
                HolidayService.adjacentWorkingDay(from, -1, holidayDates),
                "Y".equalsIgnoreCase(app.getIsHalfDay()) && "AM".equalsIgnoreCase(app.getHalfDayPeriod())
                        ? to : HolidayService.adjacentWorkingDay(to, 1, holidayDates), counts.weekly(), counts.official(),
                "Y".equalsIgnoreCase(paid) ? requested : BigDecimal.ZERO,
                "N".equalsIgnoreCase(paid) ? requested : BigDecimal.ZERO, requested,
                type == null ? null : type.getMaxDaysPerYear(), balance == null ? null : balance.getUsedDays(),
                balance == null ? null : balance.getPendingDays(), balance == null ? null : balance.getBalanceDays(),
                app.getResumptionDate() == null ? null : HolidayService.calendarDate(app.getResumptionDate()),
                app.getResumptionStatus(), app.getResumptionRemarks());
    }

    // Get Action Logs for Application
    public List<TALeaveActionLog> getActionLogs(Integer leaveAppId) {
        return leaveActionLogRepository.findByLeaveApply_LeaveAppIdOrderByActionDateAsc(leaveAppId);
    }
}
