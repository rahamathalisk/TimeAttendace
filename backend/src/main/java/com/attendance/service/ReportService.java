package com.attendance.service;

import com.attendance.security.UserPrincipal;

import com.attendance.entity.*;
import com.attendance.repository.*;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.core.io.ClassPathResource;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

@Service
public class ReportService {

    @Autowired
    private LeaveService leaveService;

    @Autowired
    private MasterService masterService;


    @Autowired
    private LiveAttendanceReport liveAttendance;

    @Autowired
    private TAEmployeeRepository employeeRepository;

    @Autowired
    private TADepartmentRepository departmentRepository;

    @Autowired
    private TALocationRepository locationRepository;

    @Autowired
    private TATimeAttendDataRepository attendDataRepository;


    @Autowired
    private TATimeAttendEntryRepository attendEntryRepository;



    // Generate Leave Application PDF
    public byte[] generateLeavePrintPdf(Integer leaveAppId, UserPrincipal user, String locale) throws Exception {
        ReportLanguage lang = ReportLanguage.from(locale);
        TALeaveApply app = leaveService.getLeaveApplication(leaveAppId, user);
        Optional<TAEmployee> empOpt = masterService.getEmployeeByEmpNo(app.getEmpNo());
        TAEmployee emp = empOpt.orElse(null);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriter.getInstance(document, out);

        document.open();

        // Header with Company Logo & Title
        String subTitle = lang.label("Doc No:") + " " + app.getDocNo() + "  |  " + lang.label("Date:") + " " + new SimpleDateFormat("dd/MM/yyyy").format(app.getCreDt());
        addReportHeaderWithLogo(document, "LEAVE APPLICATION FORM", subTitle, lang);

        // Employee Info Table
        PdfPTable empTable = new PdfPTable(2);
        empTable.setWidthPercentage(100);
        lang.setTableDirection(empTable);
        empTable.setSpacingAfter(15);

        addTableCell(empTable, lang.label("Employee No:"), true, lang);
        addTableCell(empTable, app.getEmpNo(), false, lang);
        addTableCell(empTable, lang.label("Employee Name:"), true, lang);
        addTableCell(empTable, emp != null ? emp.getEmpName() : lang.label("N/A"), false, lang);
        addTableCell(empTable, lang.label("Department:"), true, lang);
        addTableCell(empTable, (emp != null && emp.getDeptCode() != null) ? resolveDepartmentName(emp.getDeptCode()) : lang.label("N/A"), false, lang);
        addTableCell(empTable, lang.label("Leave Type:"), true, lang);
        addTableCell(empTable, lang.label(app.getLeaveType().getLeaveName()), false, lang);
        addTableCell(empTable, lang.label("Status:"), true, lang);
        addTableCell(empTable, lang.status(app.getApprovalStatus()), false, lang);

        document.add(empTable);

        // Leave Details Table
        PdfPTable detailsTable = new PdfPTable(2);
        detailsTable.setWidthPercentage(100);
        lang.setTableDirection(detailsTable);
        detailsTable.setSpacingAfter(15);

        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy");
        addTableCell(detailsTable, lang.label("From Date:"), true, lang);
        addTableCell(detailsTable, df.format(app.getFromDate()), false, lang);
        addTableCell(detailsTable, lang.label("To Date:"), true, lang);
        addTableCell(detailsTable, df.format(app.getToDate()), false, lang);
        addTableCell(detailsTable, lang.label("Total Days:"), true, lang);
        addTableCell(detailsTable, app.getTotalDays() + " " + lang.label("Day(s)"), false, lang);
        if (app.getActualDays() != null) {
            addTableCell(detailsTable, lang.label("Actual Days Used:"), true, lang);
            addTableCell(detailsTable, app.getActualDays() + " " + lang.label("Day(s)"), false, lang);
        }
        if (app.getResumptionDate() != null) {
            addTableCell(detailsTable, lang.label("Duty Resumption Date:"), true, lang);
            addTableCell(detailsTable, df.format(app.getResumptionDate()) + " (" + lang.label(app.getResumptionStatus() != null ? app.getResumptionStatus() : "NONE") + ")", false, lang);
        }
        addTableCell(detailsTable, lang.label("Half Day:"), true, lang);
        addTableCell(detailsTable, "Y".equalsIgnoreCase(app.getIsHalfDay()) ? (lang.label("Yes") + " (" + lang.status(app.getHalfDayPeriod()) + ")") : lang.label("No"), false, lang);
        addTableCell(detailsTable, lang.label("Reason:"), true, lang);
        addTableCell(detailsTable, app.getReason() != null ? app.getReason() : "-", false, lang);
        addTableCell(detailsTable, lang.label("Contact Phone:"), true, lang);
        addTableCell(detailsTable, app.getContactPhone() != null ? app.getContactPhone() : "-", false, lang);

        document.add(detailsTable);

        // Approval Trail Table
        lang.paragraph(document, lang.label("Approval Workflow History"), 12, true, Color.DARK_GRAY, 0, 8, true);

        PdfPTable trailTable = new PdfPTable(4);
        trailTable.setWidthPercentage(100);
        lang.setTableDirection(trailTable);
        trailTable.setWidths(lang.columnWidths(2f, 2f, 2f, 4f));
        trailTable.setSpacingBefore(5);
        trailTable.setSpacingAfter(25);

        addHeaderCell(trailTable, lang.label("Date"), lang);
        addHeaderCell(trailTable, lang.label("Action"), lang);
        addHeaderCell(trailTable, lang.label("Performed By"), lang);
        addHeaderCell(trailTable, lang.label("Comments"), lang);

        List<TALeaveActionLog> logs = leaveService.getActionLogs(leaveAppId);
        for (TALeaveActionLog log : logs) {
            addTableCell(trailTable, new SimpleDateFormat("dd/MM/yyyy HH:mm").format(log.getActionDate()), false, lang);
            addTableCell(trailTable, lang.leaveAction(log.getActionType()), false, lang);
            addTableCell(trailTable, log.getActionByName() != null ? log.getActionByName() : log.getActionBy(), false, lang);
            addTableCell(trailTable, lang.leaveComment(log.getActionType(), log.getComments()), false, lang);
        }

        document.add(trailTable);

        // Signature Section
        PdfPTable sigTable = new PdfPTable(3);
        sigTable.setWidthPercentage(100);
        lang.setTableDirection(sigTable);
        addTableCell(sigTable, "\n\n___________________\n" + lang.label("Employee Signature"), false, lang);
        addTableCell(sigTable, "\n\n___________________\n" + lang.label("Manager Approval"), false, lang);
        addTableCell(sigTable, "\n\n___________________\n" + lang.label("HR Stamp & Date"), false, lang);
        document.add(sigTable);

        document.close();
        return out.toByteArray();
    }

    private static final String[] ATTENDANCE_COLUMNS = {
        "Date", "Shift", "In", "Out", "In location", "Out location",
        "Scheduled", "Attended", "Late", "Authorized", "Shortage", "Status"
    };

    public LiveAttendanceReport.Report attendanceReport(LiveAttendanceReport.Type type, String empNo,
            Integer deptCode, Integer locCode, String grade, Date from, Date to) {
        return liveAttendance.generate(type, empNo, deptCode, locCode, grade, from, to);
    }

    public byte[] generateAttendancePdf(LiveAttendanceReport.Report report, String locale) throws Exception {
        ReportLanguage lang = ReportLanguage.from(locale);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 28, 28, 30, 30);
        PdfWriter.getInstance(document, out);
        document.open();
        addReportHeaderWithLogo(document, reportTitle(report.type()),
                period(report, lang), lang);
        if (report.employees().isEmpty()) {
            reportParagraph(document, lang.label("No records match the selected period and filters."), 11, false, lang);
        }
        for (LiveAttendanceReport.EmployeeReport group : report.employees()) {
            var employee = group.employee();
            lang.paragraph(document, employee.number() + "  " + value(employee.name()),
                    12, true, new Color(10, 68, 81), 12, 4, true);
            reportParagraph(document, employeeContext(employee, lang), 9, false, lang);
            reportParagraph(document, totalsLine(group.totals(), lang), 9, true, lang);
            PdfPTable table = new PdfPTable(lang.arabic()
                    ? lang.columnWidths(3.1f, 2.4f, 1.2f, 1.2f, 2.0f, 2.0f, 1.55f, 1.55f, 1.25f, 1.75f, 1.7f, 2.2f)
                    : new float[]{2.2f, 2.6f, 1.6f, 1.6f, 2.4f, 2.4f, 1.55f, 1.55f, .8f, 1.55f, 2f, 2.1f});
            table.setWidthPercentage(100);
            lang.setTableDirection(table);
            table.setHeaderRows(1);
            for (String column : ATTENDANCE_COLUMNS) {
                PdfPCell cell = lang.cell(lang.label(column), 8, true, Color.WHITE);
                cell.setBackgroundColor(new Color(24, 91, 112));
                cell.setBorderColor(new Color(211, 224, 228));
                cell.setPadding(4);
                cell.setNoWrap(!lang.arabic());
                table.addCell(cell);
            }
            for (LiveAttendanceReport.Day day : group.days()) {
                String[] values = attendanceCells(day, lang);
                for (int col = 0; col < values.length; col++) {
                    boolean emphasis = col == 10 && day.shortage() > 0;
                    Color ink = emphasis ? new Color(146, 55, 12) : new Color(31, 48, 62);
                    PdfPCell cell = lang.cell(values[col], 8, emphasis, ink);
                    cell.setPadding(4);
                    cell.setBorderColor(new Color(211, 224, 228));
                    if (col >= 6 && col <= 10 && !lang.arabic()) cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    table.addCell(cell);
                }
            }
            document.add(table);
        }
        lang.paragraph(document, lang.label("Report totals") + "  |  " + totalsLine(report.totals(), lang),
                10, true, new Color(31, 48, 62), 10, 0, true);
        document.close();
        return out.toByteArray();
    }

    public byte[] exportAttendanceToExcel(LiveAttendanceReport.Report report, String locale) throws Exception {
        ReportLanguage lang = ReportLanguage.from(locale);
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(lang.label(report.type() == LiveAttendanceReport.Type.SHORTAGE ? "Shortage" : "Detail"));
            sheet.setRightToLeft(lang.arabic());
            var headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            CellStyle header = workbook.createCellStyle();
            header.setFont(headerFont);
            header.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            sheet.createRow(0).createCell(0).setCellValue(lang.label(reportTitle(report.type())));
            sheet.createRow(1).createCell(0).setCellValue(period(report, lang));
            sheet.createRow(2).createCell(0).setCellValue(totalsLine(report.totals(), lang));
            String[] identity = {"Employee No", "Employee", "Company", "Department", "Job title", "Grade"};
            Row columns = sheet.createRow(4);
            int col = 0;
            for (String name : identity) {
                columns.createCell(col).setCellValue(lang.label(name));
                columns.getCell(col++).setCellStyle(header);
            }
            for (String name : ATTENDANCE_COLUMNS) {
                columns.createCell(col).setCellValue(lang.label(name));
                columns.getCell(col++).setCellStyle(header);
            }
            int index = 5;
            for (var group : report.employees()) {
                var e = group.employee();
                String[] profile = {e.number(), e.name(), e.company(), e.department(), e.jobTitle(), lang.status(e.grade())};
                for (var day : group.days()) {
                    Row row = sheet.createRow(index++);
                    col = 0;
                    for (String text : profile) row.createCell(col++).setCellValue(value(text));
                    for (String text : attendanceCells(day, lang)) row.createCell(col++).setCellValue(text);
                }
            }
            sheet.createFreezePane(0, 5);
            for (int i = 0; i < identity.length + ATTENDANCE_COLUMNS.length; i++) {
                sheet.setColumnWidth(i, ((i >= 6 && i <= 9) || (i >= 12 && i <= 16) ? 15 : 24) * 256);
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private static void reportParagraph(Document doc, String text, int size, boolean bold, ReportLanguage lang) throws Exception {
        lang.paragraph(doc, text, size, bold, new Color(31, 48, 62), 0, 6, false);
    }

    private static String period(LiveAttendanceReport.Report report, ReportLanguage lang) {
        if (!lang.arabic()) return report.from() + " to " + report.to();
        return "من " + lang.date(report.from()) + " إلى " + lang.date(report.to());
    }

    private static String reportTitle(LiveAttendanceReport.Type type) {
        return type == LiveAttendanceReport.Type.SHORTAGE ? "Time & Attendance | Shortage Report" : "Time & Attendance | Detail Report";
    }

    private static String[] attendanceCells(LiveAttendanceReport.Day day, ReportLanguage lang) {
        return new String[]{lang.date(day.date()) + " " + day.date().getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, lang.locale()),
                day.shift(), combinePunches(day.inTime(), day.secondIn()),
                day.secondOut().isBlank() ? day.outTime() : combinePunches(day.firstOut(), day.secondOut()),
                value(day.inLocation()), value(day.outLocation()), LiveAttendanceReport.hours(day.scheduled()),
                LiveAttendanceReport.hours(day.attended()), LiveAttendanceReport.hours(day.late()),
                LiveAttendanceReport.hours(day.authorized()), lang.shortage(day.shortage()), lang.status(day.status())};
    }

    private static String combinePunches(String first, String second) {
        return first.equals(second) || second.isBlank() ? first : first.isBlank() ? second : first + " / " + second;
    }

    private static String employeeContext(LiveAttendanceReport.Employee employee, ReportLanguage lang) {
        return java.util.stream.Stream.of(employee.company(), employee.department(), employee.jobTitle(), lang.status(employee.grade()))
                .filter(item -> item != null && !item.isBlank()).collect(java.util.stream.Collectors.joining("  |  "));
    }

    private static String value(String text) { return text == null ? "" : text; }

    private static String totalsLine(LiveAttendanceReport.Totals totals, ReportLanguage lang) {
        return lang.label("Scheduled") + " " + LiveAttendanceReport.hours(totals.scheduled())
                + "  |  " + lang.label("Attended") + " " + LiveAttendanceReport.hours(totals.attended())
                + "  |  " + lang.label("Late") + " " + LiveAttendanceReport.hours(totals.late())
                + "  |  " + lang.label("Authorized") + " " + LiveAttendanceReport.hours(totals.authorized())
                + "  |  " + lang.label("Shortage") + " " + lang.shortage(totals.shortage());
    }

    private void addReportHeaderWithLogo(Document document, String reportTitle, String subTitle, ReportLanguage lang) throws Exception {
        PdfPTable headerTable = new PdfPTable(3);
        headerTable.setWidthPercentage(100);
        lang.setTableDirection(headerTable);
        headerTable.setWidths(new float[]{1.6f, 6.8f, 1.6f});
        headerTable.setSpacingAfter(14);

        // Left Cell: Company Logo
        PdfPCell logoCell = new PdfPCell();
        logoCell.setBorder(Rectangle.BOTTOM);
        logoCell.setBorderColor(new Color(209, 213, 219));
        logoCell.setBorderWidthBottom(1f);
        logoCell.setPaddingBottom(8);
        logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        logoCell.setHorizontalAlignment(Element.ALIGN_LEFT);

        Image logoImg = loadCompanyLogo();
        if (logoImg != null) {
            logoImg.scaleToFit(56, 56);
            logoCell.addElement(logoImg);
        } else {
            logoCell.addElement(new Phrase(""));
        }
        headerTable.addCell(logoCell);

        // Center Cell: Company Name + Report Title + Subtitle
        PdfPCell titleCell = new PdfPCell();
        titleCell.setBorder(Rectangle.BOTTOM);
        titleCell.setBorderColor(new Color(209, 213, 219));
        titleCell.setBorderWidthBottom(1f);
        titleCell.setPaddingBottom(8);
        titleCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        titleCell.setHorizontalAlignment(Element.ALIGN_CENTER);

        PdfPTable titles = new PdfPTable(1);
        titles.setWidthPercentage(100);
        PdfPCell company = lang.plainCell(lang.label("UNION OF AUTOMOBILE AGENTS - KUWAIT"), 10, true,
                new Color(30, 58, 138), Element.ALIGN_CENTER);
        company.setPaddingBottom(3);
        titles.addCell(company);
        PdfPCell title = lang.plainCell(lang.label(reportTitle), 16, true, Color.DARK_GRAY, Element.ALIGN_CENTER);
        title.setPaddingBottom(7);
        titles.addCell(title);
        if (subTitle != null && !subTitle.isEmpty()) {
            titles.addCell(lang.plainCell(subTitle, 9, false, Color.GRAY, Element.ALIGN_CENTER));
        }
        titleCell.addElement(titles);
        headerTable.addCell(titleCell);

        // Right Cell: Empty spacer for symmetrical centering
        PdfPCell rightCell = new PdfPCell(new Phrase(""));
        rightCell.setBorder(Rectangle.BOTTOM);
        rightCell.setBorderColor(new Color(209, 213, 219));
        rightCell.setBorderWidthBottom(1f);
        rightCell.setPaddingBottom(8);
        headerTable.addCell(rightCell);

        document.add(headerTable);
    }

    private Image loadCompanyLogo() {
        try {
            ClassPathResource resource = new ClassPathResource("logo.jpg");
            if (resource.exists()) {
                try (java.io.InputStream is = resource.getInputStream()) {
                    byte[] bytes = is.readAllBytes();
                    return Image.getInstance(bytes);
                }
            }
        } catch (Exception ignored) {}

        String[] fallbackPaths = {
            "d:/CAO_Time Attendance/frontend/public/logo.jpg",
            "../frontend/public/logo.jpg",
            "frontend/public/logo.jpg"
        };
        for (String p : fallbackPaths) {
            try {
                java.io.File f = new java.io.File(p);
                if (f.exists()) {
                    return Image.getInstance(f.getAbsolutePath());
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private void addTableCell(PdfPTable table, String text, boolean isBold, ReportLanguage lang) {
        PdfPCell cell = lang.cell(text, 9, isBold, Color.BLACK);
        cell.setPadding(5);
        table.addCell(cell);
    }

    private void addHeaderCell(PdfPTable table, String text, ReportLanguage lang) {
        PdfPCell cell = lang.cell(text, 9, true, Color.WHITE);
        cell.setBackgroundColor(new Color(41, 128, 185));
        cell.setPadding(6);
        table.addCell(cell);
    }

    public List<Map<String, Object>> getAttendanceEnquiryList(String empNo, Integer deptCode,
            Integer locCode, String grade, Date from, Date to) {
        var report = attendanceReport(LiveAttendanceReport.Type.DETAIL, empNo, deptCode, locCode, grade, from, to);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (var group : report.employees()) {
            for (var day : group.days()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("empNo", group.employee().number());
                row.put("empName", group.employee().name());
                row.put("deptName", group.employee().department());
                row.put("attendDate", day.date());
                row.put("dayName", day.date().getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH));
                row.put("inTime", day.inTime());
                row.put("outTime", day.outTime());
                row.put("workHours", LiveAttendanceReport.hours(day.attended()));
                row.put("totalHours", day.attended() / 60.0);
                row.put("lateMinutes", day.late());
                row.put("shortageMinutes", day.shortage());
                row.put("status", day.status());
                rows.add(row);
            }
        }
        return rows;
    }

    // Legacy AttendanceAdmin Enquiry Modes: IO / IN / OUT (Raw Biometric & GPS Punches), O (Official Duties), P (Permissions)
    public List<Map<String, Object>> getTransactionEnquiryList(String empNo, Integer deptCode, Integer locCode, String jrsrInd, String filterType, Date fromDate, Date toDate) {
        Date sDate = fromDate != null ? fromDate : new Date(System.currentTimeMillis() - 30L * 24 * 3600 * 1000);
        Date eDate = toDate != null ? toDate : new Date();

        Calendar cal = Calendar.getInstance();
        cal.setTime(sDate);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        Date normalizedStart = cal.getTime();

        cal.setTime(eDate);
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
        Date normalizedEnd = cal.getTime();

        String targetEmpNo = (empNo != null && !empNo.trim().isEmpty() && !"ALL".equalsIgnoreCase(empNo)) ? empNo.trim() : null;
        String cleanJrSr = (jrsrInd != null && !jrsrInd.trim().isEmpty() && !"A".equalsIgnoreCase(jrsrInd.trim())) ? jrsrInd.trim() : null;
        String mode = (filterType != null && !filterType.trim().isEmpty()) ? filterType.trim().toUpperCase() : "IO";

        Map<String, TAEmployee> empMap = new HashMap<>();
        employeeRepository.findAll().forEach(e -> {
            if (e.getEmpNo() != null) empMap.put(e.getEmpNo(), e);
        });

        Map<Integer, String> deptMap = new HashMap<>();
        departmentRepository.findAll().forEach(d -> deptMap.put(d.getDeptCode(), d.getDeptName()));

        Map<Integer, String> locMap = new HashMap<>();
        locationRepository.findAll().forEach(l -> locMap.put(l.getLocCode(), l.getLocDesc()));

        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm");
        SimpleDateFormat dayFormat = new SimpleDateFormat("EEE");

        List<Map<String, Object>> result = new ArrayList<>();

        if ("O".equals(mode) || "C".equals(mode) || "OUT_DUTY".equals(mode) || "P".equals(mode) || "PERMISSION".equals(mode)) {
            String dbType = ("P".equals(mode) || "PERMISSION".equals(mode)) ? "P" : "C";
            List<TATimeAttendEntry> entries = attendEntryRepository.searchEntries(targetEmpNo, dbType, normalizedStart, normalizedEnd);
            for (TATimeAttendEntry e : entries) {
                TAEmployee emp = empMap.get(e.getEmpNo());
                if (deptCode != null && (emp == null || !deptCode.equals(emp.getDeptCode()))) continue;
                if (locCode != null && (emp == null || !locCode.equals(emp.getLocCode()))) continue;
                if (cleanJrSr != null && (emp == null || !cleanJrSr.equalsIgnoreCase(emp.getJrsrInd()))) continue;

                Map<String, Object> m = new LinkedHashMap<>();
                m.put("docNo", e.getDocNo());
                m.put("empNo", e.getEmpNo());
                m.put("empName", emp != null ? emp.getEmpName() : ("Employee #" + e.getEmpNo()));
                m.put("deptName", (emp != null && emp.getDeptCode() != null) ? deptMap.getOrDefault(emp.getDeptCode(), "Dept #" + emp.getDeptCode()) : "-");
                m.put("locName", (emp != null && emp.getLocCode() != null) ? locMap.getOrDefault(emp.getLocCode(), "Location #" + emp.getLocCode()) : "-");
                m.put("dayName", e.getTransactionDate() != null ? dayFormat.format(e.getTransactionDate()) : "-");
                m.put("date", e.getTransactionDate() != null ? df.format(e.getTransactionDate()) : "-");
                m.put("fromTime", e.getTransactionTime() != null ? tf.format(e.getTransactionTime()) : (e.getWorkStartTime() != null ? tf.format(e.getWorkStartTime()) : "-"));
                m.put("toTime", e.getTransactionTimeTo() != null ? tf.format(e.getTransactionTimeTo()) : (e.getWorkEndTime() != null ? tf.format(e.getWorkEndTime()) : "-"));
                m.put("noOfHrs", e.getNoOfHrs() != null ? e.getNoOfHrs() : "-");
                m.put("device", e.getAuthType() != null ? e.getAuthType() : "MANUAL");
                m.put("workLocation", e.getWorkLocation() != null ? e.getWorkLocation() : (e.getRemarks() != null ? e.getRemarks() : "-"));
                m.put("remarks", e.getRemarks() != null ? e.getRemarks() : "-");
                m.put("type", "P".equals(dbType) ? "PERMISSION" : "OUT_DUTY");
                result.add(m);
            }
            return result;
        }

        // Otherwise IO, IN (1), or OUT (2) raw punches
        Integer inOrOut = null;
        if ("IN".equals(mode) || "1".equals(mode)) inOrOut = 1;
        else if ("OUT".equals(mode) || "2".equals(mode)) inOrOut = 2;

        List<TATimeAttendData> punches = attendDataRepository.searchPunchedDetails(targetEmpNo, deptCode, locCode, normalizedStart, normalizedEnd, inOrOut);
        for (TATimeAttendData p : punches) {
            if (p.getId() == null) continue;
            TAEmployee emp = empMap.get(p.getEmpNo());
            if (deptCode != null && (emp == null || !deptCode.equals(emp.getDeptCode())) && !deptCode.equals(p.getShop())) continue;
            if (locCode != null && (emp == null || !locCode.equals(emp.getLocCode())) && !locCode.equals(p.getLocation())) continue;
            if (cleanJrSr != null && (emp == null || !cleanJrSr.equalsIgnoreCase(emp.getJrsrInd()))) continue;

            int tType = p.getId().getTransactionType() != null ? p.getId().getTransactionType() : 1;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("empNo", p.getEmpNo());
            m.put("empName", emp != null ? emp.getEmpName() : ("Employee #" + p.getEmpNo()));
            Integer dCode = p.getShop() != null ? p.getShop() : (emp != null ? emp.getDeptCode() : null);
            Integer lCode = p.getLocation() != null ? p.getLocation() : (emp != null ? emp.getLocCode() : null);
            m.put("deptName", p.getShopName() != null ? p.getShopName() : (dCode != null ? deptMap.getOrDefault(dCode, "Dept #" + dCode) : "-"));
            m.put("locName", p.getLocationName() != null ? p.getLocationName() : (lCode != null ? locMap.getOrDefault(lCode, "Location #" + lCode) : "-"));
            m.put("dayName", p.getId().getTransactionDate() != null ? dayFormat.format(p.getId().getTransactionDate()) : "-");
            m.put("date", p.getId().getTransactionDate() != null ? df.format(p.getId().getTransactionDate()) : "-");
            m.put("time", p.getId().getTransactionTime() != null ? tf.format(p.getId().getTransactionTime()) : "-");
            m.put("type", tType == 2 ? "OUT" : "IN");
            m.put("latitude", p.getLatitude() != null ? p.getLatitude() : "-");
            m.put("longitude", p.getLongitude() != null ? p.getLongitude() : "-");
            m.put("device", p.getAuthType() != null ? p.getAuthType() : "BIOMETRIC");
            m.put("geoLocationAddress", p.getGeoLocationAddress() != null ? p.getGeoLocationAddress() : (p.getRemarks() != null ? p.getRemarks() : "-"));
            m.put("remarks", p.getRemarks() != null ? p.getRemarks() : "-");
            result.add(m);
        }
        return result;
    }

    private String resolveDepartmentName(Integer deptCode) {
        if (deptCode == null) return "-";
        return departmentRepository.findById(deptCode)
                .map(TADepartment::getDeptName)
                .filter(name -> name != null && !name.trim().isEmpty())
                .orElse("Dept #" + deptCode);
    }
}

