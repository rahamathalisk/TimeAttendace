package com.attendance.service;

import com.attendance.service.LiveAttendanceReport.Day;
import com.attendance.service.LiveAttendanceReport.Interval;
import com.attendance.service.LiveAttendanceReport.Punch;
import com.attendance.service.LiveAttendanceReport.Shift;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LiveAttendanceReportTest {
    private static final LocalDate DATE = LocalDate.of(2026, 11, 30);
    private static final Shift DAY = new Shift(DATE, LocalTime.of(8, 0), LocalTime.of(16, 0), null, null, 0, 10);

    private Punch in(int h, int m) { return new Punch(DATE.atTime(h, m), 1, "Office"); }
    private Punch out(int h, int m) { return new Punch(DATE.atTime(h, m), 2, "Office"); }
    private Interval permission(int from, int to) { return new Interval(DATE.atTime(from, 0), DATE.atTime(to, 0)); }

    private Day calculate(Shift shift, List<Punch> punches, Interval... permissions) {
        return LiveAttendanceReport.calculate(DATE, DATE.plusDays(2).atStartOfDay(), shift, null, null,
                punches, List.of(permissions), null, List.of());
    }

    @Test
    void breakIsUnpaidAndApprovedPermissionOnlyCreditsUnworkedTime() {
        var punches = List.of(in(8, 0), out(12, 0), in(13, 0), out(16, 0));
        var unpaid = calculate(DAY, punches);
        assertEquals(420, unpaid.attended());
        assertEquals(60, unpaid.shortage());
        assertEquals("12:00", unpaid.firstOut());
        assertEquals("13:00", unpaid.secondIn());
        var paid = calculate(DAY, punches, permission(11, 14));
        assertEquals(420, paid.attended());
        assertEquals(60, paid.authorized());
        assertEquals(0, paid.shortage());
    }

    @Test
    void duplicateAdjustmentPunchesAndOverlappingOffShiftPermissionCountOnce() {
        var row = calculate(DAY, List.of(in(8, 0), in(8, 0), out(12, 0), out(12, 0)),
                permission(18, 20), permission(19, 20));
        assertEquals(240, row.attended());
        assertEquals(120, row.authorized());
        assertEquals(120, row.shortage());
        assertEquals("Shortage", row.status());
    }

    @Test
    void outGraceWaivesOnlyAnEligibleEarlyExit() {
        var eligible = calculate(DAY, List.of(in(8, 0), out(15, 50)));
        assertEquals(470, eligible.attended());
        assertEquals(10, eligible.graceWaived());
        assertEquals(0, eligible.shortage());
        assertEquals(11, calculate(DAY, List.of(in(8, 0), out(15, 49))).shortage());
        assertEquals(60, calculate(DAY, List.of(in(8, 0), out(12, 0), in(13, 0), out(15, 55))).shortage());
        assertEquals(480, calculate(DAY, List.of(in(8, 0))).shortage());
        assertEquals(0, calculate(DAY, List.of(in(8, 0), out(15, 50)), permission(15, 16)).graceWaived());
    }

    @Test
    void earlySecondInIsPairedWithAfternoonOut() {
        var split = new Shift(DATE, LocalTime.of(8, 0), LocalTime.NOON, LocalTime.of(13, 0), LocalTime.of(17, 0), 0, 0);
        var row = calculate(split, List.of(out(17, 0), in(8, 0), in(12, 55), out(12, 0)));
        assertEquals("12:55", row.secondIn());
        assertEquals(485, row.attended());
        var earlier = calculate(split, List.of(in(8, 0), out(12, 0), in(12, 15), out(17, 0)));
        assertEquals(525, earlier.attended());
        assertEquals("12:15", earlier.secondIn());
        var later = calculate(split, List.of(in(8, 0), out(12, 45), in(13, 0), out(17, 0)));
        assertEquals(525, later.attended());
        assertEquals("12:45", later.firstOut());
        assertEquals("Missing punch", calculate(split, List.of(in(8, 0), out(17, 0))).status());
        assertEquals(0, row.shortage());
        assertEquals("Complete", row.status());
        assertEquals(1, calculate(split, List.of(in(8, 0), out(12, 0), in(13, 0), out(16, 59))).shortage());
    }

    @Test
    void inGraceAffectsLateMinutesOnlyAndAnOpenShiftDoesNotShowAbsence() {
        var grace = new Shift(DATE, DAY.start(), DAY.end(), null, null, 10, 0);
        var atLimit = calculate(grace, List.of(in(8, 10), out(16, 0)));
        assertEquals(0, atLimit.late());
        assertEquals(10, atLimit.shortage());
        assertEquals(11, calculate(grace, List.of(in(8, 11), out(16, 0))).late());
        var open = LiveAttendanceReport.calculate(DATE, DATE.atTime(11, 0), grace, null, null,
                List.of(), List.of(), null, List.of());
        assertEquals("Scheduled", open.status());
        assertEquals(0, open.shortage());
    }

    @Test
    void overnightPunchBelongsToOneShiftAcrossMonthBoundary() {
        var night = new Shift(DATE, LocalTime.of(22, 0), LocalTime.of(6, 0), null, null, 0, 0);
        LocalDate next = DATE.plusDays(1);
        assertEquals(DATE, LiveAttendanceReport.shiftDate(next, next.atTime(6, 0), night, night));
        assertEquals(next, LiveAttendanceReport.shiftDate(next, next.atTime(21, 55), night, night));
        var row = calculate(night, List.of(in(22, 0), new Punch(next.atTime(6, 0), 2, "Office")));
        assertEquals(480, row.attended());
        assertEquals(480, row.scheduled());
        assertEquals(0, row.shortage());
    }

    @Test
    void exceptionsIdentifyConflictsButDoNotFlagPlannedLeaveOrAnOpenShift() {
        assertEquals(List.of("Missing punch", "Shortage"), calculate(DAY, List.of(in(8,0))).exceptions());
        assertEquals(List.of("No shift"), calculate(null, List.of()).exceptions());
        assertEquals(List.of("Unusual hours"), calculate(DAY, List.of(in(8,0), out(18,0))).exceptions());
        for (boolean half : List.of(false, true)) {
            var row = LiveAttendanceReport.calculate(DATE, DATE.atTime(18,0), DAY,
                    new LiveAttendanceReport.Leave(DATE, DATE, "ANNUAL", half), null,
                    List.of(in(8,0), out(12,0)), List.of(), null, List.of());
            assertEquals(!half, row.exceptions().contains("Punch during leave"));
        }
        var open = LiveAttendanceReport.calculate(DATE, DATE.atTime(10,0), DAY, null, null,
                List.of(in(8,0)), List.of(), null, List.of());
        assertEquals(List.of(), open.exceptions());
    }

    @Test
    void combinedPdfKeepsFullPeriodForShortageEmployeesOnlyAndRejectsChangedScope() {
        var full = calculate(DAY, List.of(in(8,0), out(16,0)));
        var absent = calculate(DAY, List.of());
        var none = new LiveAttendanceReport.Totals(0,0,0,0,0);
        var group1 = new LiveAttendanceReport.EmployeeReport(new LiveAttendanceReport.Employee(
                1,"X","First",null,null,null,null,null,null,null), List.of(full, absent), none);
        var group2 = new LiveAttendanceReport.EmployeeReport(new LiveAttendanceReport.Employee(
                2,"Y","Second",null,null,null,null,null,null,null), List.of(full), none);
        var report = new LiveAttendanceReport.Report(LiveAttendanceReport.Type.DETAIL, DATE, DATE,
                List.of(group1,group2), none);
        var pdf = LiveAttendanceReport.forExport(report, LiveAttendanceReport.Type.SHORTAGE, List.of(1));
        assertEquals(List.of(group1), pdf.employees());
        assertEquals(480, pdf.totals().attended());
        assertEquals(480, pdf.totals().shortage());
        for (var ids : List.of(List.of(2), List.of(1,2), List.of(1,1))) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> LiveAttendanceReport.forExport(report, LiveAttendanceReport.Type.SHORTAGE, ids));
        }
    }
}
