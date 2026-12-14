package com.attendance.service;

import com.attendance.entity.TAEmployee;
import com.attendance.entity.TALeaveAccrualLog;
import com.attendance.entity.TALeaveBalance;
import com.attendance.entity.TALeaveType;
import com.attendance.repository.TAEmployeeRepository;
import com.attendance.repository.TALeaveAccrualLogRepository;
import com.attendance.repository.TALeaveBalanceRepository;
import com.attendance.repository.TALeaveTypeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;
import static org.mockito.MockMakers.SUBCLASS;

class LeaveAccrualTest {
    @Test
    void missedMonthCanBePostedOnceAndTwelveCreditsEarnThirtyDays() {
        LeaveService service = new LeaveService();
        ReflectionTestUtils.setField(service, "workflow", mock(LeaveWorkflowService.class, withSettings().mockMaker(SUBCLASS)));
        var types = mock(TALeaveTypeRepository.class, withSettings().mockMaker(SUBCLASS));
        var balances = mock(TALeaveBalanceRepository.class, withSettings().mockMaker(SUBCLASS));
        var logs = mock(TALeaveAccrualLogRepository.class, withSettings().mockMaker(SUBCLASS));
        var employees = mock(TAEmployeeRepository.class, withSettings().mockMaker(SUBCLASS));
        ReflectionTestUtils.setField(service, "leaveTypeRepository", types);
        ReflectionTestUtils.setField(service, "leaveBalanceRepository", balances);
        ReflectionTestUtils.setField(service, "leaveAccrualLogRepository", logs);
        ReflectionTestUtils.setField(service, "employeeRepository", employees);

        var annual = new TALeaveType();
        annual.setLeaveCode("ANNUAL");
        annual.setLeaveTypeId(1);
        var employee = new TAEmployee();
        employee.setEmpSeq(1);
        employee.setEmpNo("QA");
        var balance = new TALeaveBalance();
        balance.setLeaveType(annual);
        balance.setEntitledDays(new BigDecimal("30.00"));
        Set<String> posted = new HashSet<>();
        int year = YearMonth.now(ZoneId.of("Asia/Kuwait")).getYear() - 1;

        when(types.findFirstByLeaveCodeIgnoreCaseAndStatusOrderByLeaveTypeIdAsc("ANNUAL", "A"))
                .thenReturn(Optional.of(annual));
        when(employees.findByStatus("A")).thenReturn(List.of(employee));
        when(balances.findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(1, 1, year, "A"))
                .thenReturn(Optional.of(balance));
        when(balances.save(balance)).thenReturn(balance);
        when(logs.findEmployeesCreditedForMonth(eq(1), anyString()))
                .thenAnswer(call -> posted.contains(call.getArgument(1)) ? Set.of(1) : Set.of());
        when(logs.save(any(TALeaveAccrualLog.class))).thenAnswer(call -> {
            TALeaveAccrualLog log = call.getArgument(0);
            posted.add(log.getAccrualMonth());
            return log;
        });

        assertEquals(0, balance.getBalanceDays().compareTo(BigDecimal.ZERO));
        String february = YearMonth.of(year, 2).toString();
        String january = YearMonth.of(year, 1).toString();
        service.runMonthlyLeaveAccrual("SYSTEM_AUTO", february);
        assertEquals(new BigDecimal("2.50"), balance.getBalanceDays());
        service.runMonthlyLeaveAccrual("ADMIN", january);
        service.runMonthlyLeaveAccrual("ADMIN", january);
        assertEquals(new BigDecimal("5.00"), balance.getBalanceDays());
        assertEquals(february, balance.getLastAccrualMonth());

        for (int month = 3; month <= 12; month++) {
            service.runMonthlyLeaveAccrual("ADMIN", YearMonth.of(year, month).toString());
        }
        assertEquals(new BigDecimal("30.00"), balance.getBalanceDays());
        assertEquals(new BigDecimal("30.00"), balance.getEntitledDays());
        assertEquals(12, posted.size());
        annual.setMonthlyAccrualDays(new BigDecimal("3.25"));
        service.runMonthlyLeaveAccrual("ADMIN", january);
        assertEquals(new BigDecimal("30.00"), balance.getBalanceDays());
        balance.setAccruedDays(BigDecimal.ZERO);
        when(balances.findByEmpSeqAndLeaveType_LeaveTypeIdAndLeaveYearAndStatus(1, 1, year + 1, "A"))
                .thenReturn(Optional.of(balance));
        service.runMonthlyLeaveAccrual("ADMIN", YearMonth.of(year + 1, 1).toString());
        assertEquals(new BigDecimal("3.25"), balance.getBalanceDays());
        assertThrows(IllegalArgumentException.class,
                () -> service.runMonthlyLeaveAccrual("ADMIN", YearMonth.now(ZoneId.of("Asia/Kuwait")).plusMonths(1).toString()));
    }
}
