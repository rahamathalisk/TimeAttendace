package com.attendance.service;

import com.attendance.entity.TALeaveBalance;
import com.attendance.entity.TALeaveType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static java.math.BigDecimal.*;
import static org.junit.jupiter.api.Assertions.*;

class LeaveInsightsTest {
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 3);
    private static final YearMonth MONTH = YearMonth.from(THURSDAY);
    private static final BigDecimal RATE = new BigDecimal("2.50");
    private static final List<TeamLeaveCalendar.Person> TEAM = List.of(
            new TeamLeaveCalendar.Person(1, "One", null, null),
            new TeamLeaveCalendar.Person(2, "Two", null, null),
            new TeamLeaveCalendar.Person(3, "Future", THURSDAY.plusMonths(1), null),
            new TeamLeaveCalendar.Person(4, "Former", null, THURSDAY.minusDays(1)));

    @Test
    void coverageCountsConcurrentAbsencesOncePerEmployee() {
        var morning = new TeamLeaveCalendar.Absence(1, THURSDAY, THURSDAY, "AM");
        var afternoon = new TeamLeaveCalendar.Absence(2, THURSDAY, THURSDAY, "PM");
        var day = TeamLeaveCalendar.availability(THURSDAY, null, 1, TEAM, List.of(morning, afternoon, morning), null);
        assertEquals(2, day.teamSize());
        assertEquals(1, day.available());
        assertFalse(day.overlap());
        assertFalse(day.belowMinimum());
        assertEquals(2, day.away().size());
        var extra = new TeamLeaveCalendar.Absence(1, THURSDAY, THURSDAY, "PM");
        day = TeamLeaveCalendar.availability(THURSDAY, null, 1, TEAM, List.of(morning, afternoon, extra), extra);
        assertTrue(day.overlap());
        assertTrue(day.belowMinimum());
        assertEquals("Full day", day.away().get(0).period());
        assertEquals(0, day.available());
    }

    @Test
    void holidaysAndWeekendsDoNotRaiseMinimumStaffingAlerts() {
        var away = List.of(new TeamLeaveCalendar.Absence(1, THURSDAY, THURSDAY.plusDays(3), null));
        for (int offset = 0; offset < 3; offset++) {
            var day = TeamLeaveCalendar.availability(THURSDAY.plusDays(offset), offset == 0 ? "Closed" : null,
                    2, TEAM, away, null);
            assertFalse(day.working());
            assertFalse(day.belowMinimum());
        }
        assertTrue(TeamLeaveCalendar.availability(THURSDAY.plusDays(3), null, 2, TEAM, away, null).belowMinimum());
        assertFalse(TeamLeaveCalendar.availability(THURSDAY.plusDays(3), null, 0, TEAM, away, null).belowMinimum());
    }

    @Test
    void annualStatementFollowsReservationDecisionAndFridayCreditExactlyOnce() {
        var balance = new TALeaveBalance();
        var type = new TALeaveType();
        type.setLeaveCode("ANNUAL");
        balance.setLeaveType(type);
        balance.setOpeningBalance(TEN);
        balance.setEntitledDays(valueOf(30));
        balance.setAccruedDays(RATE);
        balance.setUsedDays(valueOf(3));
        var account = EmployeeLeaveStatement.account(balance, List.of(
                new EmployeeLeaveStatement.Event(1, null, "MONTHLY_ACCRUAL", MONTH.toString(), null, null,
                        null, null, ZERO, ZERO, ZERO, ZERO, RATE),
                movement("RESERVED", 0, 4, 0), movement("APPROVED", 4, -4, 0),
                movement("RESUMPTION_APPROVED", -1, 0, 1)));
        assertFalse(account.reconstructed());
        assertEquals(List.of(10d, 12.5, 8.5, 8.5, 9.5),
                account.lines().stream().map(l -> l.running().doubleValue()).toList());
        assertEquals(balance.getBalanceDays(), account.available());
        assertEquals(ONE, account.lines().get(4).fridayCredit());
    }

    private EmployeeLeaveStatement.Event movement(String name, int used, int pending, int returned) {
        return new EmployeeLeaveStatement.Event(1, null, name, null, 123, 555, THURSDAY, THURSDAY.plusDays(3),
                valueOf(used), valueOf(pending), valueOf(returned), ZERO, valueOf(-used - pending));
    }

    @Test
    void olderFixedAllowanceIsReconciledWithoutAnnualAccrual() {
        var balance = new TALeaveBalance();
        var type = new TALeaveType();
        type.setLeaveCode("SICK");
        type.setMaxDaysPerYear(valueOf(15));
        balance.setLeaveType(type);
        balance.setUsedDays(valueOf(3));
        balance.setAccruedDays(TEN);
        var account = EmployeeLeaveStatement.account(balance, List.of(movement("Earlier request", 3, 0, 0)));
        assertTrue(account.reconstructed());
        assertEquals(ZERO, account.accrued());
        assertEquals(valueOf(15), account.lines().get(0).running());
        assertEquals(valueOf(12), account.available());
    }

    @Test
    void previewCapsBeforePendingAndNeverCreditsAnAlreadyPostedMonth() {
        var employee = new AccrualMonitor.Staff(1, "E", "One", true, null, null, valueOf(89), TEN, null, 3);
        var row = AccrualMonitor.estimate(employee, MONTH, RATE, false);
        assertEquals(79, row.before().intValueExact());
        assertEquals(80, row.after().intValueExact());
        assertEquals(1, row.credit().intValueExact());
        assertEquals(new BigDecimal("1.50"), row.ignored());
        assertTrue(AccrualMonitor.estimate(employee, MONTH, RATE, true).posted());
        var legacy = new AccrualMonitor.Staff(1, "E", "One", true, null, null, ZERO, ZERO, "2026-12", 3);
        assertFalse(AccrualMonitor.estimate(legacy, MONTH, RATE, false).eligible());
        assertEquals(ZERO, AccrualMonitor.estimate(legacy, MONTH, RATE, false).credit());
    }

    @Test
    void rejectsFutureOrInvalidMonthsAndSkipsStaffOutsideTheirEmployment() {
        for (String month : List.of("2026-00", "2026-13", "9999-01", "01-2026", "")) {
            assertThrows(IllegalArgumentException.class, () -> AccrualMonitor.period(month));
        }
        for (var employee : List.of(
                new AccrualMonitor.Staff(1, "E", "One", false, null, null, ZERO, ZERO, null, 1),
                new AccrualMonitor.Staff(2, "N", "Two", true, MONTH.atEndOfMonth().plusDays(1), null, ZERO, ZERO, null, 1),
                new AccrualMonitor.Staff(3, "P", "Three", true, null, MONTH.atDay(1).minusDays(1), ZERO, ZERO, null, 1))) {
            var row = AccrualMonitor.estimate(employee, MONTH, RATE, false);
            assertFalse(row.eligible());
            assertEquals(ZERO, row.credit());
        }
    }
}
