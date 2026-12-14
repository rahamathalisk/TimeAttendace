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
import com.lowagie.text.pdf.PdfContentByte;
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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

@Service
public class ReportService {

    @Autowired
    private LeaveService leaveService;

    @Autowired
    private MasterService masterService;

    @Autowired
    private LeaveRequestDetailsService requestDetails;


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



    private static final ReportLanguage ENGLISH = ReportLanguage.from("en");
    private static final ReportLanguage ARABIC = ReportLanguage.from("ar");
    private static final Color REPORT_TEAL = new Color(24, 91, 112);
    private static final Color REPORT_INK = new Color(31, 48, 62);
    private static final Color REPORT_RULE = new Color(211, 224, 228);
    private static final Color REPORT_TINT = new Color(242, 248, 250);
    private static final DateTimeFormatter LEAVE_PRINT_DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final float ATTENDANCE_ROW_PADDING = 1.5f;

    public byte[] generateLeavePrintPdf(Integer leaveAppId, UserPrincipal user, boolean resumption) throws Exception {
        TALeaveApply app = leaveService.getLeaveApplication(leaveAppId, user);
        if (resumption && (app.getResumptionDate() == null
                || !("APPROVED".equals(app.getResumptionStatus()) || "RESUMED".equals(app.getApprovalStatus())))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The leave resumption must be approved before printing.");
        }
        TAEmployee employee = masterService.getEmployeeByEmpNo(app.getEmpNo()).orElse(null);
        TADepartment department = employee == null || employee.getDeptCode() == null
                ? null : departmentRepository.findById(employee.getDeptCode()).orElse(null);
        TALeaveType leaveType = app.getLeaveType();
        SimpleDateFormat date = new SimpleDateFormat("dd/MM/yyyy");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriter.getInstance(document, out);
        document.open();
        addBilingualHeader(document, resumption ? "LEAVE RESUMPTION FORM" : "LEAVE APPLICATION FORM",
                null, null, false);

        PdfPTable employeeFields = leaveFields();
        Date issueDate = resumption ? app.getResumptionApprovedDt() : app.getCreDt();
        addLeaveField(employeeFields, "Document Reference:", Objects.toString(app.getDocNo(), null));
        addLeaveField(employeeFields, "Issue Date:", issueDate == null ? null : date.format(issueDate));
        addLeaveField(employeeFields, "Employee Name:", paired(employee == null ? app.getEmpName() : employee.getEmpName(),
                employee == null ? null : employee.getArEmpName()));
        addLeaveField(employeeFields, "Employee No:", app.getEmpNo());
        addLeaveField(employeeFields, "Department:", paired(department == null ? app.getDeptName() : department.getDeptName(),
                department == null ? null : department.getDeptNameAr()));
        if (!resumption) {
            var profile = requestDetails.employeeSummary(app);
            String grade = switch (Objects.toString(profile.grade(), "")) {
                case "S" -> "Senior";
                case "J" -> "Junior";
                default -> profile.grade();
            };
            addLeaveField(employeeFields, "Grade:", grade == null ? null : paired(grade, ARABIC.label(grade)));
            addLeaveField(employeeFields, "Job Title:", profile.title());
            addLeaveField(employeeFields, "Work Location:", profile.location());
        }
        addLeaveField(employeeFields, "Leave Type:", leaveType == null ? "-" : paired(leaveType.getLeaveName(),
                leaveType.getLeaveNameAr() == null || leaveType.getLeaveNameAr().isBlank()
                        ? ARABIC.label(leaveType.getLeaveName()) : leaveType.getLeaveNameAr()));
        document.add(employeeFields);

        PdfPTable fields = leaveFields();
        fields.setSpacingBefore(6);
        addLeaveField(fields, "From Date:", date.format(app.getFromDate()));
        addLeaveField(fields, "To Date:", date.format(app.getToDate()));
        addLeaveField(fields, "Total Days:", String.valueOf(app.getTotalDays()));
        if (resumption) {
            addLeaveField(fields, "Duty Resumption Date:", date.format(app.getResumptionDate()));
            addLeaveField(fields, "Resumption Status:", paired("APPROVED", ARABIC.status("APPROVED")));
            if (app.getActualDays() != null) {
                addLeaveField(fields, "Actual Days Used:", app.getActualDays().toPlainString());
            }
            addLeaveField(fields, "Resumption Remarks:", printableValue(app.getResumptionRemarks()));
        } else {
            String status = "RESUMED".equals(app.getApprovalStatus()) ? "APPROVED" : app.getApprovalStatus();
            addLeaveField(fields, "Status:", paired(status, ARABIC.status(status)));
            String halfDay = "Y".equalsIgnoreCase(app.getIsHalfDay()) ? "Yes" : "No";
            String halfDayPeriod = "Yes".equals(halfDay) ? app.getHalfDayPeriod() : null;
            addLeaveField(fields, "Half Day:", paired(halfDay, ARABIC.label(halfDay))
                    + (halfDayPeriod == null || halfDayPeriod.isBlank() ? "" : "\n" + paired(halfDayPeriod, ARABIC.status(halfDayPeriod))));
            addLeaveField(fields, "Reason:", printableValue(app.getReason()));
            addLeaveField(fields, "Contact Phone:", app.getContactPhone());
        }
        document.add(fields);

        if (!resumption) {
            var summary = leaveService.summarizeRequest(app);
            PdfPTable schedule = leaveFields();
            schedule.setSpacingBefore(6);
            addLeaveField(schedule, "Last Working Day:", LEAVE_PRINT_DATE.format(summary.lastWorkingDay()));
            addLeaveField(schedule, "Expected Resumption Date:", LEAVE_PRINT_DATE.format(summary.expectedResumptionDate()));
            addLeaveField(schedule, "Weekly Holidays:", Long.toString(summary.weeklyHolidays()));
            addLeaveField(schedule, "Official Holidays:", Long.toString(summary.officialHolidays()));
            addLeaveField(schedule, "Paid Days:", leaveDays(summary.paidDays()));
            addLeaveField(schedule, "Unpaid Days:", leaveDays(summary.unpaidDays()));
            addLeaveField(schedule, "Annual Entitlement:", leaveDays(summary.entitlement()));
            addLeaveField(schedule, "Available Balance at Print:", leaveDays(summary.availableDays()));
            document.add(schedule);
        }

        PdfPTable signatures = new PdfPTable(3);
        signatures.setWidthPercentage(100);
        signatures.setSpacingBefore(18);
        signatures.setKeepTogether(true);
        for (String label : List.of("Employee Signature", "Manager Approval", "HR Stamp & Date")) {
            PdfPCell cell = bilingualCell(paired(label, ARABIC.label(label)), 9, false, REPORT_INK, Element.ALIGN_CENTER);
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPaddingTop(48);
            cell.setPaddingBottom(8);
            cell.setCellEvent((ignored, bounds, canvases) -> {
                PdfContentByte line = canvases[PdfPTable.LINECANVAS];
                line.saveState();
                line.setColorStroke(REPORT_RULE);
                line.setLineWidth(0.8f);
                line.roundRectangle(bounds.getLeft() + 3, bounds.getBottom(),
                        bounds.getWidth() - 6, bounds.getHeight(), 4);
                line.stroke();
                line.restoreState();
            });
            signatures.addCell(cell);
        }
        document.add(signatures);
        document.close();
        return out.toByteArray();
    }

    private static String leaveDays(BigDecimal days) {
        return days == null ? null : days.stripTrailingZeros().toPlainString();
    }

    private static PdfPTable leaveFields() {
        PdfPTable fields = new PdfPTable(new float[]{1.25f, 2.5f, 1.25f});
        fields.setWidthPercentage(100);
        return fields;
    }

    private static void addLeaveField(PdfPTable fields, String label, String value) {
        PdfPCell english = bilingualCell(label, 9, true, REPORT_TEAL, Element.ALIGN_LEFT);
        PdfPCell data = bilingualCell(value == null || value.isBlank() ? "-" : value, 9, false, REPORT_INK, Element.ALIGN_CENTER);
        PdfPCell arabic = bilingualCell(ARABIC.label(label), 9, true, REPORT_TEAL, Element.ALIGN_RIGHT);
        english.setBackgroundColor(REPORT_TINT);
        arabic.setBackgroundColor(REPORT_TINT);
        boolean firstRow = fields.size() == 0;
        for (PdfPCell cell : List.of(english, data, arabic)) {
            cell.setPadding(3.5f);
            cell.setBorderColor(REPORT_RULE);
            cell.setBorderWidth(0.55f);
            if (firstRow) {
                cell.setBorderWidthTop(1.25f);
                cell.setBorderColorTop(REPORT_TEAL);
            }
            cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            fields.addCell(cell);
        }
    }

    private static PdfPCell bilingualCell(String text, int size, boolean bold, Color color, int alignment) {
        PdfPCell cell;
        if (text.contains("\n")) {
            // Choose the direction per line so English dates and durations stay in order.
            PdfPTable lines = new PdfPTable(1);
            lines.setWidthPercentage(100);
            for (String line : text.split("\n")) {
                lines.addCell(ENGLISH.plainCell(line, size, bold, color, alignment));
            }
            cell = new PdfPCell(lines);
        } else {
            cell = ENGLISH.plainCell(text, size, bold, color, alignment);
        }
        cell.setBorder(Rectangle.BOX);
        return cell;
    }

    private static String paired(String english, String arabic) {
        if (english == null || english.isBlank()) return value(arabic);
        if (arabic == null || arabic.isBlank() || english.equals(arabic)) return english;
        return english + "\n" + arabic;
    }

    private static String printableValue(String text) {
        return text == null ? "" : text.strip().replaceAll("\\s+", " ");
    }

    private static final String[] ATTENDANCE_COLUMNS = {
        "Date", "Shift", "In", "Out", "In location", "Out location",
        "Scheduled", "Attended", "Late", "Authorized", "Shortage", "Status"
    };

    public LiveAttendanceReport.Report attendanceReport(LiveAttendanceReport.Type type, String empNo,
            Integer deptCode, Integer locCode, String grade, Date from, Date to) {
        return liveAttendance.generate(type, empNo, deptCode, locCode, grade, from, to);
    }

    public byte[] generateAttendancePdf(LiveAttendanceReport.Report report) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 28, 28, 24, 24);
        PdfWriter writer = PdfWriter.getInstance(document, out);
        document.open();
        addBilingualHeader(document, "Time & Attendance",
                ARABIC.date(report.from()) + " - " + ARABIC.date(report.to()), null, true);
        if (report.employees().isEmpty()) {
            String message = "No records match the selected period and filters.";
            reportParagraph(document, message, 11, false, ENGLISH);
            reportParagraph(document, ARABIC.label(message), 11, false, ARABIC);
        }
        PdfPTable totals = report.employees().size() == 1 ? null : bilingualTotals("Report totals", report.totals());
        if (totals != null) totals.setSpacingBefore(8);
        for (int index = 0; index < report.employees().size(); index++) {
            if (index > 0) {
                document.newPage();
                addBilingualHeader(document, "Time & Attendance",
                        ARABIC.date(report.from()) + " - " + ARABIC.date(report.to()), null, true);
            }
            var group = report.employees().get(index);
            var employee = group.employee();
            PdfPTable heading = new PdfPTable(1);
            heading.setWidthPercentage(100);
            heading.setKeepTogether(true);
            heading.addCell(ENGLISH.plainCell(employee.number() + "  " + value(employee.name()),
                    12, true, new Color(10, 68, 81), Element.ALIGN_LEFT));
            document.add(heading);
            reportParagraph(document, employeeContext(employee), 9, false, ENGLISH);
            boolean hasRemarks = group.days().stream().anyMatch(day -> day.graceWaived() > 0 || day.outageCause() != null || !day.approvedCorrections().isEmpty());
            boolean hasSplitShift = group.days().stream().anyMatch(day -> day.shift().contains(" / "));
            PdfPTable table = new PdfPTable(new float[]{2.2f, hasSplitShift ? 4.25f : 2.35f, 1.25f, 1.25f, 2.1f,
                    2.1f, 1.45f, 1.4f, 1.15f, 1.5f, 1.6f, hasRemarks ? 4.4f : 2.4f});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            for (String column : ATTENDANCE_COLUMNS) {
                String label = hasRemarks && "Status".equals(column) ? "Status / Remarks" : column;
                PdfPCell cell = bilingualCell(paired(label, ARABIC.label(label)), 8, true, Color.WHITE, Element.ALIGN_CENTER);
                cell.setBackgroundColor(REPORT_TEAL);
                cell.setBorderColor(REPORT_RULE);
                cell.setPadding(4);
                table.addCell(cell);
            }
            for (LiveAttendanceReport.Day day : group.days()) {
                String[] values = attendanceCells(day, ENGLISH);
                var dayOfWeek = day.date().getDayOfWeek();
                values[0] = ARABIC.date(day.date()) + " "
                        + dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, ENGLISH.locale());
                String remarks = attendanceRemarks(day, ENGLISH);
                if (!remarks.isBlank()) values[11] += "\n" + remarks;
                for (int col = 0; col < values.length; col++) {
                    boolean emphasis = col == 10 && day.shortage() > 0;
                    Color ink = emphasis ? new Color(146, 55, 12) : REPORT_INK;
                    PdfPCell cell = bilingualCell(values[col], 8, emphasis, ink,
                            col == 0 || (col == 11 && !remarks.isBlank()) ? Element.ALIGN_LEFT : Element.ALIGN_CENTER);
                    cell.setPadding(4);
                    cell.setPaddingTop(ATTENDANCE_ROW_PADDING);
                    cell.setPaddingBottom(ATTENDANCE_ROW_PADDING);
                    cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                    cell.setBorderColor(REPORT_RULE);
                    table.addCell(cell);
                }
            }
            PdfPCell footer = new PdfPCell(bilingualTotals("Employee totals", group.totals()));
            footer.setColspan(ATTENDANCE_COLUMNS.length);
            footer.setBorder(Rectangle.NO_BORDER);
            footer.setPaddingTop(4);
            table.addCell(footer);
            int days = group.days().size();
            if (days >= 28 && days <= 31) {
                fitMonthlyAttendanceRows(document, writer, table, index == report.employees().size() - 1 ? totals : null, days);
            }
            document.add(table);
        }
        if (totals != null) document.add(totals);
        document.close();
        return out.toByteArray();
    }

    private static void fitMonthlyAttendanceRows(Document document, PdfWriter writer,
            PdfPTable table, PdfPTable totals, int days) {
        float width = document.right() - document.left();
        table.setTotalWidth(width);
        float available = writer.getVerticalPosition(true) - document.bottom() - 3;
        if (totals != null) {
            totals.setTotalWidth(width);
            available -= totals.getTotalHeight() + totals.spacingBefore();
        }
        float padding = ATTENDANCE_ROW_PADDING + (available - table.getTotalHeight()) / (2 * days);
        padding = Math.max(0.75f, Math.min(4, padding));
        for (int row = table.getHeaderRows(); row < table.getHeaderRows() + days; row++) {
            for (PdfPCell cell : table.getRow(row).getCells()) {
                cell.setPaddingTop(padding);
                cell.setPaddingBottom(padding);
            }
        }
        table.calculateHeights(true);
    }

    private static PdfPTable bilingualTotals(String title, LiveAttendanceReport.Totals totals) {
        String[] labels = {"Scheduled", "Attended", "Late", "Authorized", "Shortage"};
        String[] values = {LiveAttendanceReport.hours(totals.scheduled()), LiveAttendanceReport.hours(totals.attended()),
                LiveAttendanceReport.hours(totals.late()), LiveAttendanceReport.hours(totals.authorized()),
                ENGLISH.shortage(totals.shortage())};
        Color ink = REPORT_INK;
        PdfPTable summary = new PdfPTable(labels.length);
        summary.setWidthPercentage(100);
        summary.setKeepTogether(true);
        PdfPCell heading = inlineBilingualLabel(title, 9, ink, Element.ALIGN_LEFT);
        heading.setColspan(labels.length);
        heading.setPaddingBottom(4);
        summary.addCell(heading);
        for (int i = 0; i < labels.length; i++) {
            PdfPTable metric = new PdfPTable(1);
            PdfPCell caption = inlineBilingualLabel(labels[i], 8, ink, Element.ALIGN_CENTER);
            caption.setPaddingBottom(2);
            metric.addCell(caption);
            metric.addCell(ENGLISH.plainCell(values[i], 8, true, ink, Element.ALIGN_CENTER));
            PdfPCell cell = new PdfPCell(metric);
            cell.setBackgroundColor(REPORT_TINT);
            cell.setBorderColor(REPORT_RULE);
            cell.setPadding(3);
            summary.addCell(cell);
        }
        return summary;
    }

    private static PdfPCell inlineBilingualLabel(String label, int size, Color ink, int alignment) {
        PdfPCell cell = ENGLISH.plainCell(label + " / " + ARABIC.label(label), size, true, ink, alignment);
        cell.setRunDirection(PdfWriter.RUN_DIRECTION_LTR);
        cell.setNoWrap(true);
        return cell;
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
            columns.createCell(col).setCellValue(lang.label("Remarks"));
            columns.getCell(col).setCellStyle(header);
            CellStyle remarksStyle = workbook.createCellStyle();
            remarksStyle.setWrapText(true);
            int index = 5;
            for (var group : report.employees()) {
                var e = group.employee();
                String[] profile = {e.number(), e.name(), e.company(), e.department(), e.jobTitle(), lang.status(e.grade())};
                for (var day : group.days()) {
                    Row row = sheet.createRow(index++);
                    col = 0;
                    for (String text : profile) row.createCell(col++).setCellValue(value(text));
                    for (String text : attendanceCells(day, lang)) row.createCell(col++).setCellValue(text);
                    var remarks = row.createCell(col);
                    remarks.setCellValue(attendanceRemarks(day, lang));
                    remarks.setCellStyle(remarksStyle);
                }
            }
            sheet.createFreezePane(0, 5);
            for (int i = 0; i < identity.length + ATTENDANCE_COLUMNS.length; i++) {
                sheet.setColumnWidth(i, ((i >= 6 && i <= 9) || (i >= 12 && i <= 16) ? 15 : 24) * 256);
            }
            sheet.setColumnWidth(identity.length + ATTENDANCE_COLUMNS.length, 46 * 256);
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
                LiveAttendanceReport.hours(day.authorized()), lang.shortage(day.shortage()),
                lang.status(day.outageCause() == null ? day.status() : day.outageCause())};
    }

    private static String combinePunches(String first, String second) {
        return first.equals(second) || second.isBlank() ? first : first.isBlank() ? second : first + " / " + second;
    }

    private static String attendanceRemarks(LiveAttendanceReport.Day day, ReportLanguage lang) {
        List<String> remarks = new ArrayList<>();
        if (day.remarks() != null) remarks.add(printableValue(day.remarks()));
        if (day.graceWaived() > 0) {
            remarks.add(lang.label("OUT grace") + " " + LiveAttendanceReport.hours(day.graceWaived()));
        }
        for (var correction : day.approvedCorrections()) {
            remarks.add(lang.label("IN".equals(correction.direction()) ? "Approved IN correction" : "Approved OUT correction")
                    + " " + correction.time());
        }
        return String.join("\n", remarks);
    }

    private static String employeeContext(LiveAttendanceReport.Employee employee) {
        return java.util.stream.Stream.of(employee.jobTitle(), employee.department())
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

    private void addBilingualHeader(Document document, String title, String subtitle,
            String subtitleArabic, boolean compact) throws Exception {
        PdfPTable titles = new PdfPTable(1);
        titles.setWidthPercentage(100);
        String company = "UNION OF AUTOMOBILE AGENTS - KUWAIT";
        Color companyInk = new Color(30, 58, 138);
        PdfPCell companyCell = compact ? inlineBilingualLabel(company, 9, companyInk, Element.ALIGN_CENTER)
                : bilingualCell(paired(company, ARABIC.label(company)), 9, true, companyInk, Element.ALIGN_CENTER);
        companyCell.setBorder(Rectangle.NO_BORDER);
        companyCell.setPaddingBottom(compact ? 2 : 3);
        titles.addCell(companyCell);
        PdfPCell heading = compact ? inlineBilingualLabel(title, 14, Color.DARK_GRAY, Element.ALIGN_CENTER)
                : bilingualCell(paired(title, ARABIC.label(title)), 15, true, Color.DARK_GRAY, Element.ALIGN_CENTER);
        heading.setBorder(Rectangle.NO_BORDER);
        titles.addCell(heading);
        if (subtitle != null) {
            PdfPCell dates = bilingualCell(paired(subtitle, subtitleArabic), 9, false, Color.GRAY, Element.ALIGN_CENTER);
            dates.setBorder(Rectangle.NO_BORDER);
            dates.setPaddingTop(compact ? 3 : 5);
            titles.addCell(dates);
        }
        PdfPTable headerTable = new PdfPTable(3);
        headerTable.setWidthPercentage(100);
        headerTable.setWidths(new float[]{1.6f, 6.8f, 1.6f});
        headerTable.setSpacingAfter(8);

        int bottomPadding = compact ? 5 : 8;
        // Left Cell: Company Logo
        PdfPCell logoCell = new PdfPCell();
        logoCell.setBorder(Rectangle.BOTTOM);
        logoCell.setBorderColor(new Color(209, 213, 219));
        logoCell.setBorderWidthBottom(1f);
        logoCell.setPaddingBottom(bottomPadding);
        logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        logoCell.setHorizontalAlignment(Element.ALIGN_LEFT);

        Image logoImg = loadCompanyLogo();
        if (logoImg != null) {
            int logoSize = compact ? 40 : 56;
            logoImg.scaleToFit(logoSize, logoSize);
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
        titleCell.setPaddingBottom(bottomPadding);
        titleCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        titleCell.setHorizontalAlignment(Element.ALIGN_CENTER);

        titleCell.addElement(titles);
        headerTable.addCell(titleCell);

        // Right Cell: Empty spacer for symmetrical centering
        PdfPCell rightCell = new PdfPCell(new Phrase(""));
        rightCell.setBorder(Rectangle.BOTTOM);
        rightCell.setBorderColor(new Color(209, 213, 219));
        rightCell.setBorderWidthBottom(1f);
        rightCell.setPaddingBottom(bottomPadding);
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
                row.put("outageCause", day.outageCause());
                row.put("remarks", day.remarks());
                row.put("approvedCorrections", day.approvedCorrections());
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

}
