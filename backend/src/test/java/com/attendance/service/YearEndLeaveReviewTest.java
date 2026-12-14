package com.attendance.service;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static com.attendance.service.YearEndLeaveReview.*;
import static java.math.BigDecimal.*;
import static org.junit.jupiter.api.Assertions.*;

class YearEndLeaveReviewTest {
    @Test void eligibilityProtectsManualMissingOpenYearsAndOutstandingRequests() {
        assertEquals("Protected opening", state(true, false, ONE, ZERO, 0, 0, false));
        assertEquals("No opening yet", state(true, false, null, ZERO, 0, 0, false));
        assertEquals("Matched", state(true, true, ZERO, ZERO, 0, 0, false));
        assertEquals("Year in progress", state(false, true, ONE, ZERO, 0, 0, false));
        assertEquals("Check 90-day limit", state(true, true, ONE, ZERO, 0, 0, true));
        assertEquals("Awaiting leave decisions", state(true, true, ONE, ONE, 0, 0, false));
        assertEquals("Awaiting leave decisions", state(true, true, ONE, ZERO, 1, 0, false));
        assertEquals("Awaiting leave decisions", state(true, true, ONE, ZERO, 0, 1, false));
        assertEquals("Ready to review", state(true, true, ONE.negate(), ZERO, 0, 0, false));
    }

    @Test void bothVersionsAndTheExactAmountAreRequired() {
        Row row = new Row(2025, 1, "108", "Test", 1, 2L, 3, 4L, TEN, ONE, valueOf(9), true,
                ZERO, 0, 0, "Ready to review");
        assertTrue(matches(row, new Decision(2025,1,1,2,3,4,new BigDecimal("9.00"),"checked")));
        assertFalse(matches(row, new Decision(2025,1,1,1,3,4,valueOf(9),"stale closing")));
        assertFalse(matches(row, new Decision(2025,1,1,2,3,3,valueOf(9),"stale opening")));
        assertFalse(matches(row, new Decision(2025,1,1,2,3,4,ONE,"wrong delta")));
    }
}
