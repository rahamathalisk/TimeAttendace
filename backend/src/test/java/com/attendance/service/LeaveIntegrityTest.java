package com.attendance.service;

import com.attendance.dto.LeaveResumptionRequest;
import com.attendance.entity.TALeaveApply;
import com.attendance.entity.TALeaveBalance;
import com.attendance.entity.TALeaveType;
import com.attendance.repository.*;
import com.attendance.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LeaveIntegrityTest {
    private final LeaveService service = new LeaveService();
    private final TALeaveApplyRepository requests = wire("leaveApplyRepository", TALeaveApplyRepository.class);
    private final TALeaveBalanceRepository balances = wire("leaveBalanceRepository", TALeaveBalanceRepository.class);
    private final LeaveWorkflowService workflow = wire("workflow", LeaveWorkflowService.class);
    private final UserPrincipal admin = new UserPrincipal("admin", "2", "Admin", "", 2, "A");

    private <T> T wire(String field, Class<T> type) {
        var dependency = mock(type, withSettings().mockMaker(MockMakers.SUBCLASS));
        ReflectionTestUtils.setField(service, field, dependency);
        return dependency;
    }

    private TALeaveBalance balance(int year, int opening) {
        var type = new TALeaveType();
        type.setLeaveCode("ANNUAL");
        type.setLeaveTypeId(1);
        var balance = new TALeaveBalance();
        balance.setEmpSeq(1);
        balance.setEmpNo("1");
        balance.setLeaveYear(year);
        balance.setOpeningBalance(BigDecimal.valueOf(opening));
        balance.setLeaveType(type);
        when(balances.findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(1, 1, year, "A"))
                .thenReturn(Optional.of(balance));
        return balance;
    }

    private TALeaveApply request() {
        var app = new TALeaveApply();
        app.setEmpSeq(1);
        app.setEmpNo("1");
        app.setLeaveAppId(10);
        app.setFromDate(Date.valueOf("2024-12-26"));
        app.setToDate(app.getFromDate());
        app.setTotalDays(BigDecimal.ONE);
        app.setApprovalStatus("APPROVED");
        app.setResumptionStatus("PENDING");
        when(requests.findForDecision(10)).thenReturn(Optional.of(app));
        return app;
    }

    @Test
    void returnAfterWeekendKeepsOriginalChargeAndReconcilesOnlyAutomaticOpenings() {
        var previous = balance(2024, 20);
        previous.setUsedDays(BigDecimal.valueOf(2));
        var next = balance(2025, 18);
        next.setAutoCarry(true);
        var manual = balance(2026, 12);
        var app = request();
        app.setLeaveType(previous.getLeaveType());
        app.setFromDate(Date.valueOf("2024-12-25"));
        app.setTotalDays(BigDecimal.valueOf(2));
        app.setResumptionDate(Date.valueOf("2024-12-29"));
        var history = wire("balanceHistory", LeaveBalanceHistory.class);
        var holidays = wire("holidays", HolidayService.class);
        var logs = wire("leaveAccrualLogRepository", TALeaveAccrualLogRepository.class);
        wire("leaveActionLogRepository", TALeaveActionLogRepository.class);
        wire("employeeRepository", TAEmployeeRepository.class);
        wire("departmentRepository", TADepartmentRepository.class);
        wire("audit", ManualAudit.class);
        when(workflow.decide(app, LeaveWorkflowService.Type.RESUMPTION, admin, "APPROVE")).thenReturn(true);
        when(requests.save(app)).thenReturn(app);
        when(holidays.dates()).thenReturn(List.of());
        when(holidays.chargeableDays(any(), any())).thenCallRealMethod();
        when(holidays.namesBetween(any(), any())).thenReturn(java.util.Map.of());
        // A Friday hold from a second request is still outstanding.
        previous.setPendingDays(BigDecimal.ONE);
        next.setOpeningBalance(BigDecimal.valueOf(17));
        service.processResumptionApproval(10, new LeaveResumptionRequest(), admin);
        assertEquals(BigDecimal.valueOf(2), app.getActualDays());
        assertEquals(BigDecimal.valueOf(17), next.getOpeningBalance());
        verifyNoInteractions(logs);

        app.setResumptionStatus("PENDING");
        app.setActualDays(null);
        app.setToDate(Date.valueOf("2024-12-27"));
        previous.setUsedDays(BigDecimal.valueOf(3));
        next.setOpeningBalance(BigDecimal.valueOf(16));
        when(history.heldFridays(10)).thenReturn(1L);
        service.processResumptionApproval(10, new LeaveResumptionRequest(), admin);
        assertEquals(BigDecimal.valueOf(17), next.getOpeningBalance());
        assertEquals(BigDecimal.valueOf(12), manual.getOpeningBalance());
        verify(logs).save(argThat(row -> "CARRY_FORWARD".equals(row.getAccrualType())
                && BigDecimal.ONE.compareTo(row.getDaysCredited()) == 0));
    }

    @Test
    void fixedAllowanceDoesNotIncludeOldOpening() {
        var sick = balance(2025, 10);
        sick.getLeaveType().setLeaveCode("SICK");
        sick.getLeaveType().setMaxDaysPerYear(BigDecimal.valueOf(15));
        sick.setPendingDays(BigDecimal.ONE);
        assertEquals(BigDecimal.valueOf(14), sick.getBalanceDays());
    }

    @Test
    void futureReturnBlockedOnSubmissionAndApproval() {
        var app = request();
        var input = new LeaveResumptionRequest();
        input.setResumptionDate(Date.valueOf(LocalDate.now(ZoneId.of("Asia/Kuwait")).plusDays(1)));
        app.setResumptionStatus(null);
        assertThrows(IllegalArgumentException.class, () -> service.submitResumption(10, input, "1", "Test"));
        app.setResumptionDate(input.getResumptionDate());
        app.setResumptionStatus("PENDING");
        assertThrows(IllegalArgumentException.class, () -> service.processResumptionApproval(10, input, admin));
        verify(requests, never()).save(any());
    }

    @Test
    void independentReviewerRequiredForLeaveAndReturnEvenWithoutSteps() {
        var own = request();
        own.setEmpNo(admin.getEmpNo());
        var realWorkflow = new LeaveWorkflowService(null, null);
        for (var type : LeaveWorkflowService.Type.values()) {
            assertThrows(AccessDeniedException.class, () -> realWorkflow.decide(own, type, admin, "APPROVE"));
        }
    }
}
