package com.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PhaseFiveTest {
    private static final LocalDate TODAY = LocalDate.of(2026,12,15);

    @Test
    void overdueUsesTheCurrentLevelAndIncludesThe24HourBoundary() {
        LocalDateTime now=TODAY.atTime(14,30);
        assertFalse(ApprovalCover.overdue(null,now));
        assertFalse(ApprovalCover.overdue(now.minusHours(24).plusSeconds(1),now));
        assertTrue(ApprovalCover.overdue(now.minusHours(24),now));
    }

    @Test
    void allowsSingleDayCoverButRejectsPastAndInvertedPeriods() {
        ApprovalCover.checkDates(TODAY,TODAY,TODAY);
        assertThrows(IllegalArgumentException.class,()->ApprovalCover.checkDates(TODAY.minusDays(1),TODAY,TODAY));
        assertThrows(IllegalArgumentException.class,()->ApprovalCover.checkDates(TODAY.plusDays(1),TODAY,TODAY));
        assertThrows(IllegalArgumentException.class,()->ApprovalCover.checkDates(null,TODAY,TODAY));
    }

    private MonthSignoff.Summary month(boolean closed,int pending,MonthSignoff.Signature previous) {
        return new MonthSignoff.Summary("2026-11",closed,10,null,List.of(),pending,"hash",previous,false);
    }

    @Test
    void requiresAnExplicitReviewOfCompletedMonthsWithNoPendingCorrections() {
        var sign=new MonthSignoff.Decision("2026-11","hash",0,true," Checked ","SIGN");
        assertEquals("Checked",MonthSignoff.validate(month(true,0,null),sign));
        assertThrows(IllegalArgumentException.class,()->MonthSignoff.validate(month(false,0,null),sign));
        assertThrows(IllegalArgumentException.class,()->MonthSignoff.validate(month(true,1,null),sign));
        assertThrows(IllegalArgumentException.class,()->MonthSignoff.validate(month(true,0,null),
                new MonthSignoff.Decision("2026-11","hash",0,false,"Checked","SIGN")));
        assertThrows(IllegalArgumentException.class,()->MonthSignoff.validate(month(true,0,null),
                new MonthSignoff.Decision("2026-11","old",0,true,"Checked","SIGN")));
    }

    @Test
    void reopeningRequiresSignedVersionAndReason() {
        var signed=new MonthSignoff.Signature("SIGNED","hash","TA-1","a",null,"ok",1);
        var view=month(true,0,signed);
        for (int rev : List.of(0,1)) {
            var invalid=new MonthSignoff.Decision("2026-11","hash",rev,false,rev==0?"stale":" ","REOPEN");
            assertThrows(IllegalArgumentException.class,()->MonthSignoff.validate(view,invalid));
        }
        assertEquals("Corrected",MonthSignoff.validate(view,new MonthSignoff.Decision("2026-11","hash",1,false,"Corrected","REOPEN")));
        var mapper=new ObjectMapper();
        assertNotEquals(MonthSignoff.digest(mapper,List.of(1,2)),MonthSignoff.digest(mapper,List.of(2,1)));
    }

    private MockMultipartFile sheet(boolean formula,int line) throws Exception {
        try(var book=new XSSFWorkbook(); var out=new ByteArrayOutputStream()) {
            var sheet=book.createSheet();
            var header=sheet.createRow(0);
            int n=0;
            for(String field:BulkSetup.Kind.OPENING.headers) header.createCell(n++).setCellValue(field);
            var row=sheet.createRow(line);
            row.createCell(0).setCellValue("00108");
            row.createCell(1).setCellValue(2026);
            if(formula) row.createCell(2).setCellFormula("1+2");
            else row.createCell(2).setCellValue(2.5);
            book.write(out);
            return new MockMultipartFile("file","leave.xlsx",null,out.toByteArray());
        }
    }

    @Test
    void preservesEmployeeIdentifiersAndDecimalDaysInThePreview() throws Exception {
        var doc=sheet(false,1);
        assertEquals(List.of("00108","2026","2.5"),BulkSetup.parse(BulkSetup.Kind.OPENING,doc).get(2));
        assertThrows(IllegalArgumentException.class,()->BulkSetup.parse(BulkSetup.Kind.SHIFT,doc));
    }

    @Test
    void rejectsFormulaCellsAndExcessRows() {
        assertThrows(IllegalArgumentException.class,()->BulkSetup.parse(BulkSetup.Kind.OPENING,sheet(true,1)));
        assertThrows(IllegalArgumentException.class,()->BulkSetup.parse(BulkSetup.Kind.OPENING,sheet(false,201)));
    }
}
