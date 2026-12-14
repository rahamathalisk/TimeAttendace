package com.attendance.service;

import com.attendance.entity.TALeaveApply;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LeaveResumptionDatesTest {
    private final LocalDate plannedEnd = LocalDate.of(2027, 7, 8);

    @Test
    void fullDayLeaveEndsBeforeFinalPlannedDayWhenEmployeeReturnsThatDay() {
        assertEquals(plannedEnd.minusDays(1), LeaveService.leaveThroughDate(plannedEnd, plannedEnd, false));
    }

    @Test
    void sameDayReturnPreservesHalfDayLeave() {
        assertEquals(plannedEnd, LeaveService.leaveThroughDate(plannedEnd, plannedEnd, true));
    }

    @Test
    void laterReturnKeepsLeaveThroughThePriorDate() {
        assertEquals(plannedEnd.plusDays(2), LeaveService.leaveThroughDate(plannedEnd, plannedEnd.plusDays(3), false));
    }

    @Test
    void leaveDatesSerializeWithoutShiftingToThePriorUtcDay() {
        TALeaveApply request = new TALeaveApply();
        request.setFromDate(Date.from(Instant.parse("2027-03-08T21:00:00Z")));
        request.setToDate(java.sql.Date.valueOf("2027-03-10"));
        request.setResumptionDate(java.sql.Date.valueOf("2027-03-11"));

        var json = new ObjectMapper().valueToTree(request);
        assertEquals("2027-03-09", json.get("fromDate").asText());
        assertEquals("2027-03-10", json.get("toDate").asText());
        assertEquals("2027-03-11", json.get("resumptionDate").asText());
    }
}
