package com.attendance.service;

import com.attendance.security.UserPrincipal;

import com.attendance.entity.*;
import com.attendance.repository.*;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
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
    private AttendanceService attendanceService;

    @Autowired
    private TAEmployeeRepository employeeRepository;

    @Autowired
    private TADepartmentRepository departmentRepository;

    @Autowired
    private TALocationRepository locationRepository;

    @Autowired
    private TATimeAttendDataRepository attendDataRepository;

    @Autowired
    private TATimeAttendSummryRepository attendSummryRepository;

    @Autowired
    private TATimeAttendEntryRepository attendEntryRepository;

    @Autowired
    private TAShiftRepository shiftRepository;

    @Autowired
    private TALeaveApplyRepository leaveApplyRepository;

    // Generate Leave Application PDF
    public byte[] generateLeavePrintPdf(Integer leaveAppId, UserPrincipal user) throws Exception {
        TALeaveApply app = leaveService.getLeaveApplication(leaveAppId, user);
        Optional<TAEmployee> empOpt = masterService.getEmployeeByEmpNo(app.getEmpNo());
        TAEmployee emp = empOpt.orElse(null);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriter.getInstance(document, out);

        document.open();

        // Header with Company Logo & Title
        String subTitle = "Doc No: " + app.getDocNo() + "  |  Date: " + new SimpleDateFormat("dd/MM/yyyy").format(app.getCreDt());
        addReportHeaderWithLogo(document, "LEAVE APPLICATION FORM", subTitle);

        // Employee Info Table
        PdfPTable empTable = new PdfPTable(2);
        empTable.setWidthPercentage(100);
        empTable.setSpacingAfter(15);

        addTableCell(empTable, "Employee No:", true);
        addTableCell(empTable, app.getEmpNo(), false);
        addTableCell(empTable, "Employee Name:", true);
        addTableCell(empTable, emp != null ? emp.getEmpName() : "N/A", false);
        addTableCell(empTable, "Department:", true);
        addTableCell(empTable, (emp != null && emp.getDeptCode() != null) ? resolveDepartmentName(emp.getDeptCode()) : "N/A", false);
        addTableCell(empTable, "Leave Type:", true);
        addTableCell(empTable, app.getLeaveType().getLeaveName(), false);
        addTableCell(empTable, "Status:", true);
        addTableCell(empTable, app.getApprovalStatus(), false);

        document.add(empTable);

        // Leave Details Table
        PdfPTable detailsTable = new PdfPTable(2);
        detailsTable.setWidthPercentage(100);
        detailsTable.setSpacingAfter(15);

        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy");
        addTableCell(detailsTable, "From Date:", true);
        addTableCell(detailsTable, df.format(app.getFromDate()), false);
        addTableCell(detailsTable, "To Date:", true);
        addTableCell(detailsTable, df.format(app.getToDate()), false);
        addTableCell(detailsTable, "Total Days:", true);
        addTableCell(detailsTable, app.getTotalDays() + " Day(s)", false);
        if (app.getActualDays() != null) {
            addTableCell(detailsTable, "Actual Days Used:", true);
            addTableCell(detailsTable, app.getActualDays() + " Day(s)", false);
        }
        if (app.getResumptionDate() != null) {
            addTableCell(detailsTable, "Duty Resumption Date:", true);
            addTableCell(detailsTable, df.format(app.getResumptionDate()) + " (" + (app.getResumptionStatus() != null ? app.getResumptionStatus() : "NONE") + ")", false);
        }
        addTableCell(detailsTable, "Half Day:", true);
        addTableCell(detailsTable, "Y".equalsIgnoreCase(app.getIsHalfDay()) ? ("Yes (" + app.getHalfDayPeriod() + ")") : "No", false);
        addTableCell(detailsTable, "Reason:", true);
        addTableCell(detailsTable, app.getReason() != null ? app.getReason() : "-", false);
        addTableCell(detailsTable, "Contact Phone:", true);
        addTableCell(detailsTable, app.getContactPhone() != null ? app.getContactPhone() : "-", false);

        document.add(detailsTable);

        // Approval Trail Table
        Paragraph trailTitle = new Paragraph("Approval Workflow History", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Color.DARK_GRAY));
        trailTitle.setSpacingAfter(8);
        document.add(trailTitle);

        PdfPTable trailTable = new PdfPTable(4);
        trailTable.setWidthPercentage(100);
        trailTable.setWidths(new float[]{2f, 2f, 2f, 4f});
        trailTable.setSpacingAfter(25);

        addHeaderCell(trailTable, "Date");
        addHeaderCell(trailTable, "Action");
        addHeaderCell(trailTable, "Performed By");
        addHeaderCell(trailTable, "Comments");

        List<TALeaveActionLog> logs = leaveService.getActionLogs(leaveAppId);
        for (TALeaveActionLog log : logs) {
            addTableCell(trailTable, new SimpleDateFormat("dd/MM/yyyy HH:mm").format(log.getActionDate()), false);
            addTableCell(trailTable, log.getActionType(), false);
            addTableCell(trailTable, log.getActionByName() != null ? log.getActionByName() : log.getActionBy(), false);
            addTableCell(trailTable, log.getComments() != null ? log.getComments() : "-", false);
        }

        document.add(trailTable);

        // Signature Section
        PdfPTable sigTable = new PdfPTable(3);
        sigTable.setWidthPercentage(100);
        addTableCell(sigTable, "\n\n___________________\nEmployee Signature", false);
        addTableCell(sigTable, "\n\n___________________\nManager Approval", false);
        addTableCell(sigTable, "\n\n___________________\nHR Stamp & Date", false);
        document.add(sigTable);

        document.close();
        return out.toByteArray();
    }

    public static class AttendanceRecordItem {
        private String empNo;
        private String empName;
        private String deptName;
        private Date attendDate;
        private String formattedDate;
        private String dayName;
        private String inTime;
        private String outTime;
        private String workHours;
        private Double totalHours;
        private String lateStr;
        private String earlyStr;
        private String permHours;
        private String dutyHours;
        private String overtime;
        private String status;
        private String leaveCode;
        private Integer lateMinutes;
        private Integer earlyMinutes;
        private Integer overtimeMinutes;

        public AttendanceRecordItem() {}

        public String getEmpNo() { return empNo; }
        public void setEmpNo(String empNo) { this.empNo = empNo; }

        public String getEmpName() { return empName; }
        public void setEmpName(String empName) { this.empName = empName; }

        public String getDeptName() { return deptName; }
        public void setDeptName(String deptName) { this.deptName = deptName; }

        public Date getAttendDate() { return attendDate; }
        public void setAttendDate(Date attendDate) { this.attendDate = attendDate; }

        public String getFormattedDate() { return formattedDate; }
        public void setFormattedDate(String formattedDate) { this.formattedDate = formattedDate; }

        public String getDayName() { return dayName; }
        public void setDayName(String dayName) { this.dayName = dayName; }

        public String getInTime() { return (inTime != null && !inTime.isEmpty()) ? inTime : "-"; }
        public void setInTime(String inTime) { this.inTime = inTime; }

        public String getOutTime() { return (outTime != null && !outTime.isEmpty()) ? outTime : "-"; }
        public void setOutTime(String outTime) { this.outTime = outTime; }

        // Backwards compatibility aliases
        public String getShift1In() { return getInTime(); }
        public void setShift1In(String s) { setInTime(s); }
        public String getShift1Out() { return getOutTime(); }
        public void setShift1Out(String s) { setOutTime(s); }
        public String getShift2In() { return "-"; }
        public void setShift2In(String s) {}
        public String getShift2Out() { return "-"; }
        public void setShift2Out(String s) {}

        public String getWorkHours() { return (workHours != null && !workHours.isEmpty()) ? workHours : "-"; }
        public void setWorkHours(String workHours) { this.workHours = workHours; }

        public Double getTotalHours() { return totalHours != null ? totalHours : 0.0; }
        public void setTotalHours(Double totalHours) { this.totalHours = totalHours; }

        public String getLateStr() { return (lateStr != null && !lateStr.isEmpty()) ? lateStr : "-"; }
        public void setLateStr(String lateStr) { this.lateStr = lateStr; }

        public String getEarlyStr() { return (earlyStr != null && !earlyStr.isEmpty()) ? earlyStr : "-"; }
        public void setEarlyStr(String earlyStr) { this.earlyStr = earlyStr; }

        public String getPermHours() { return (permHours != null && !permHours.isEmpty()) ? permHours : "-"; }
        public void setPermHours(String permHours) { this.permHours = permHours; }

        public String getDutyHours() { return (dutyHours != null && !dutyHours.isEmpty()) ? dutyHours : "-"; }
        public void setDutyHours(String dutyHours) { this.dutyHours = dutyHours; }

        public String getOvertime() { return (overtime != null && !overtime.isEmpty()) ? overtime : "-"; }
        public void setOvertime(String overtime) { this.overtime = overtime; }

        public String getStatus() { return status != null ? status : "PRESENT"; }
        public void setStatus(String status) { this.status = status; }

        public String getLeaveCode() { return leaveCode; }
        public void setLeaveCode(String leaveCode) { this.leaveCode = leaveCode; }

        public Integer getLateMinutes() { return lateMinutes != null ? lateMinutes : 0; }
        public void setLateMinutes(Integer lateMinutes) { this.lateMinutes = lateMinutes; }

        public Integer getEarlyMinutes() { return earlyMinutes != null ? earlyMinutes : 0; }
        public void setEarlyMinutes(Integer earlyMinutes) { this.earlyMinutes = earlyMinutes; }

        public Integer getOvertimeMinutes() { return overtimeMinutes != null ? overtimeMinutes : 0; }
        public void setOvertimeMinutes(Integer overtimeMinutes) { this.overtimeMinutes = overtimeMinutes; }
    }

    public List<AttendanceRecordItem> getUnifiedAttendanceRecords(String empNo, Date startDate, Date endDate) {
        return getUnifiedAttendanceRecords(empNo, null, null, null, startDate, endDate);
    }

    public List<AttendanceRecordItem> getUnifiedAttendanceRecords(String empNo, Integer deptCode, Integer locCode, String jrsrInd, Date startDate, Date endDate) {
        Date sDate = startDate != null ? startDate : new Date(System.currentTimeMillis() - 30L * 24 * 3600 * 1000);
        Date eDate = endDate != null ? endDate : new Date();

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

        Map<String, TAEmployee> empMap = new HashMap<>();
        employeeRepository.findAll().forEach(e -> {
            if (e.getEmpNo() != null) empMap.put(e.getEmpNo(), e);
        });

        SimpleDateFormat dateKeyFmt = new SimpleDateFormat("yyyy-MM-dd");
        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy");
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm");
        SimpleDateFormat dayFormat = new SimpleDateFormat("EEE");

        Map<String, AttendanceRecordItem> recordMap = new TreeMap<>();

        // 1. Populate from summaries if present
        if (targetEmpNo != null) {
            List<TATimeAttendSummry> summaries = attendSummryRepository.findByEmpNoAndDateRange(targetEmpNo, normalizedStart, normalizedEnd);
            TAEmployee emp = empMap.get(targetEmpNo);
            String empName = emp != null && emp.getEmpName() != null ? emp.getEmpName() : ("Employee #" + targetEmpNo);
            String deptName = (emp != null && emp.getDeptCode() != null) ? resolveDepartmentName(emp.getDeptCode()) : "Operations";

            for (TATimeAttendSummry s : summaries) {
                if (s.getTrntDate() == null) continue;
                if (s.getTime01InTime() != null || s.getTime01OutTime() != null
                        || s.getTime02InTime() != null || s.getTime02OutTime() != null || s.getLeaveCode() != null) {
                    String dateKey = dateKeyFmt.format(s.getTrntDate());
                    String key = targetEmpNo + "_" + dateKey;
                    AttendanceRecordItem item = new AttendanceRecordItem();
                    item.setEmpNo(targetEmpNo);
                    item.setEmpName(empName);
                    item.setDeptName(deptName);
                    item.setAttendDate(s.getTrntDate());
                    item.setFormattedDate(df.format(s.getTrntDate()));
                    item.setDayName(dayFormat.format(s.getTrntDate()));

                    Date firstIn = s.getTime01InTime() != null ? s.getTime01InTime() : s.getTime02InTime();
                    Date lastOut = s.getTime02OutTime() != null ? s.getTime02OutTime() : s.getTime01OutTime();
                    String inStr = firstIn != null ? tf.format(firstIn) : "-";
                    String outStr = lastOut != null ? tf.format(lastOut) : "-";
                    item.setInTime(inStr);
                    item.setOutTime(outStr);

                    int workedMinutes = punchedMinutes(s.getTime01InTime(), s.getTime01OutTime())
                            + punchedMinutes(s.getTime02InTime(), s.getTime02OutTime());
                    item.setWorkHours(workedMinutes > 0 ? formatMinutes(workedMinutes) : "-");
                    item.setTotalHours(Math.round(workedMinutes / 6.0) / 10.0);
                    item.setPermHours((s.getPermissionHours() != null && s.getPermissionHours() > 0) ? formatMinutes(s.getPermissionHours()) : "-");
                    item.setDutyHours((s.getOutDutyHours() != null && s.getOutDutyHours() > 0) ? formatMinutes(s.getOutDutyHours()) : "-");
                    
                    int lateM = s.getGraceInTime() != null ? s.getGraceInTime() : 0;
                    item.setLateMinutes(lateM);
                    item.setLateStr(lateM > 0 ? (lateM + "m") : "-");

                    int earlyM = s.getGraceOutTime() != null ? s.getGraceOutTime() : 0;
                    item.setEarlyMinutes(earlyM);
                    item.setEarlyStr(earlyM > 0 ? (earlyM + "m") : "-");

                    if (workedMinutes > 480) {
                        int otM = workedMinutes - 480;
                        item.setOvertime(formatMinutes(otM));
                        item.setOvertimeMinutes(otM);
                    } else {
                        item.setOvertime("-");
                        item.setOvertimeMinutes(0);
                    }

                    item.setLeaveCode(s.getLeaveCode());
                    item.setStatus(s.getLeaveCode() != null ? ("LEAVE (" + s.getLeaveCode() + ")") : (lateM > 0 ? "LATE" : (firstIn != null ? "PRESENT" : "ABSENT")));
                    recordMap.put(key, item);
                }
            }
        }

        // 2. Fallback / supplement from raw punches in ta_time_attend_data AND manual IN/OUT punches in ta_time_attend_entry
        List<TATimeAttendData> punches = attendDataRepository.searchPunchedDetails(targetEmpNo, deptCode, locCode, normalizedStart, normalizedEnd, null);
        Map<String, List<TATimeAttendData>> groupedPunches = new LinkedHashMap<>();
        for (TATimeAttendData p : punches) {
            if (p.getId() != null && p.getId().getTransactionDate() != null) {
                String pEmpNo = p.getEmpNo() != null ? p.getEmpNo() : (targetEmpNo != null ? targetEmpNo : "101");
                String dateKey = dateKeyFmt.format(p.getId().getTransactionDate());
                String key = pEmpNo + "_" + dateKey;
                groupedPunches.computeIfAbsent(key, k -> new ArrayList<>()).add(p);
            }
        }

        // Also synthesize punch entries from manual IN ('1') and OUT ('2') entries in ta_time_attend_entry
        List<TATimeAttendEntry> allManualEntries = attendEntryRepository.searchEntries(targetEmpNo, null, normalizedStart, normalizedEnd);
        Map<String, List<TATimeAttendEntry>> permDutyByKey = new LinkedHashMap<>();
        for (TATimeAttendEntry me : allManualEntries) {
            if (me.getEmpNo() == null || me.getTransactionDate() == null) continue;
            String dateKey = dateKeyFmt.format(me.getTransactionDate());
            String key = me.getEmpNo() + "_" + dateKey;
            if ("1".equals(me.getTransactionType()) || "2".equals(me.getTransactionType())) {
                TATimeAttendData synthetic = new TATimeAttendData();
                int pType = "1".equals(me.getTransactionType()) ? 1 : 2;
                Date pTime = me.getTransactionTime() != null ? me.getTransactionTime() : me.getTransactionDate();
                synthetic.setId(new TATimeAttendDataId(me.getEmpSeq() != null ? me.getEmpSeq() : 1, me.getTransactionDate(), pTime, pType));
                synthetic.setEmpNo(me.getEmpNo());
                synthetic.setTaStatus("A");
                synthetic.setAuthType("MISINOUT");
                groupedPunches.computeIfAbsent(key, k -> new ArrayList<>()).add(synthetic);
            } else if ("P".equalsIgnoreCase(me.getTransactionType()) || "C".equalsIgnoreCase(me.getTransactionType()) || "O".equalsIgnoreCase(me.getTransactionType())) {
                permDutyByKey.computeIfAbsent(key, k -> new ArrayList<>()).add(me);
            }
        }

        Map<String, TAShift> shiftCache = new HashMap<>();

        for (Map.Entry<String, List<TATimeAttendData>> entry : groupedPunches.entrySet()) {
            String key = entry.getKey();
            if (!recordMap.containsKey(key)) {
                List<TATimeAttendData> dayPunches = entry.getValue();
                dayPunches.sort(Comparator.comparing(a -> a.getId().getTransactionTime()));

                TATimeAttendData first = dayPunches.get(0);
                String currentEmpNo = first.getEmpNo() != null ? first.getEmpNo() : targetEmpNo;
                TAEmployee emp = empMap.get(currentEmpNo);
                String currentEmpName = emp != null && emp.getEmpName() != null ? emp.getEmpName() : ("Employee #" + currentEmpNo);
                String currentDeptName = (emp != null && emp.getDeptCode() != null) ? resolveDepartmentName(emp.getDeptCode()) : "Operations";

                // Shift & Grace lookup
                TAShift empShift = shiftCache.computeIfAbsent(currentEmpNo, k -> masterService.getShiftByEmpNo(k).orElse(null));
                int shiftStartMin = 7 * 60 + 30; // 07:30 default
                int shiftEndMin = 16 * 60 + 30;  // 16:30 default
                int graceInMin = 30;             // 30 mins grace default
                if (empShift != null) {
                    if (empShift.getShift1From() != null) {
                        Calendar sc = Calendar.getInstance();
                        sc.setTime(empShift.getShift1From());
                        shiftStartMin = sc.get(Calendar.HOUR_OF_DAY) * 60 + sc.get(Calendar.MINUTE);
                    }
                    if (empShift.getShift1To() != null) {
                        Calendar sc = Calendar.getInstance();
                        sc.setTime(empShift.getShift1To());
                        shiftEndMin = sc.get(Calendar.HOUR_OF_DAY) * 60 + sc.get(Calendar.MINUTE);
                    }
                    if (empShift.getGraceInTime() != null && empShift.getGraceInTime() > 0) {
                        graceInMin = empShift.getGraceInTime();
                    }
                }

                Date inPunch = null;
                Date outPunch = null;
                boolean hasLate = false;

                for (TATimeAttendData p : dayPunches) {
                    int type = p.getId().getTransactionType() != null ? p.getId().getTransactionType() : 1;
                    Date time = p.getId().getTransactionTime();
                    if ("L".equalsIgnoreCase(p.getTaStatus())) {
                        hasLate = true;
                    }

                    if (type == 1 && inPunch == null) {
                        inPunch = time;
                    } else if (type == 2) {
                        outPunch = time;
                    }
                }

                if (inPunch == null && (dayPunches.get(0).getId().getTransactionType() == null || dayPunches.get(0).getId().getTransactionType() == 1)) {
                    inPunch = dayPunches.get(0).getId().getTransactionTime();
                }
                if (outPunch == null && dayPunches.size() > 1) {
                    outPunch = dayPunches.get(dayPunches.size() - 1).getId().getTransactionTime();
                }

                AttendanceRecordItem item = new AttendanceRecordItem();
                item.setEmpNo(currentEmpNo);
                item.setEmpName(currentEmpName);
                item.setDeptName(currentDeptName);
                item.setAttendDate(first.getId().getTransactionDate());
                item.setFormattedDate(df.format(first.getId().getTransactionDate()));
                item.setDayName(dayFormat.format(first.getId().getTransactionDate()));

                item.setInTime(inPunch != null ? tf.format(inPunch) : "-");
                item.setOutTime((outPunch != null && !outPunch.equals(inPunch)) ? tf.format(outPunch) : "-");

                int totalMinutes = 0;
                if (inPunch != null && outPunch != null && outPunch.after(inPunch)) {
                    long diff = outPunch.getTime() - inPunch.getTime();
                    if (diff > 0) totalMinutes = (int) (diff / (1000 * 60));
                }

                if (totalMinutes > 0) {
                    item.setWorkHours(formatMinutes(totalMinutes));
                    item.setTotalHours(Math.round((totalMinutes / 60.0) * 10.0) / 10.0);
                } else {
                    item.setWorkHours("-");
                    item.setTotalHours(0.0);
                }

                // Late Calculation
                int lateM = 0;
                if (inPunch != null) {
                    Calendar ic = Calendar.getInstance();
                    ic.setTime(inPunch);
                    int inMinOfDay = ic.get(Calendar.HOUR_OF_DAY) * 60 + ic.get(Calendar.MINUTE);
                    if (inMinOfDay > shiftStartMin) {
                        lateM = inMinOfDay - shiftStartMin;
                    }
                }
                item.setLateMinutes(lateM);
                item.setLateStr(lateM > 0 ? (lateM + "m") : "-");

                // Early Departure Calculation
                int earlyM = 0;
                if (outPunch != null && !outPunch.equals(inPunch)) {
                    Calendar oc = Calendar.getInstance();
                    oc.setTime(outPunch);
                    int outMinOfDay = oc.get(Calendar.HOUR_OF_DAY) * 60 + oc.get(Calendar.MINUTE);
                    if (outMinOfDay < shiftEndMin) {
                        earlyM = shiftEndMin - outMinOfDay;
                    }
                }
                item.setEarlyMinutes(earlyM);
                item.setEarlyStr(earlyM > 0 ? (earlyM + "m") : "-");

                // Overtime Calculation
                int otMinutes = 0;
                if (totalMinutes > 480) { // worked over 8 hours
                    otMinutes = totalMinutes - 480;
                } else if (outPunch != null && !outPunch.equals(inPunch)) {
                    Calendar oc = Calendar.getInstance();
                    oc.setTime(outPunch);
                    int outMinOfDay = oc.get(Calendar.HOUR_OF_DAY) * 60 + oc.get(Calendar.MINUTE);
                    if (outMinOfDay > shiftEndMin) {
                        otMinutes = outMinOfDay - shiftEndMin;
                    }
                }
                item.setOvertimeMinutes(otMinutes);
                item.setOvertime(otMinutes > 0 ? formatMinutes(otMinutes) : "-");

                // Check Permissions & Duty from permDutyByKey
                String permStr = "-";
                String dutyStr = "-";
                List<TATimeAttendEntry> entries = permDutyByKey.get(key);
                if (entries != null) {
                    for (TATimeAttendEntry e : entries) {
                        if ("P".equalsIgnoreCase(e.getTransactionType())) {
                            permStr = (e.getNoOfHrs() != null && !e.getNoOfHrs().trim().isEmpty()) ? (e.getNoOfHrs() + "h") : "Granted";
                        } else if ("D".equalsIgnoreCase(e.getTransactionType()) || "C".equalsIgnoreCase(e.getTransactionType()) || "O".equalsIgnoreCase(e.getTransactionType())) {
                            dutyStr = (e.getNoOfHrs() != null && !e.getNoOfHrs().trim().isEmpty()) ? (e.getNoOfHrs() + "h") : "Duty";
                        }
                    }
                }

                item.setPermHours(permStr);
                item.setDutyHours(dutyStr);

                // Status: LATE if flagged L or late exceeds grace period
                if (hasLate || (lateM > graceInMin)) {
                    item.setStatus("LATE");
                } else {
                    item.setStatus("PRESENT");
                }

                recordMap.put(key, item);
            }
        }

        // 2b. Also include standalone Permission / Out Duty days where no biometric punch occurred (QA-APP-09)
        for (Map.Entry<String, List<TATimeAttendEntry>> pdEntry : permDutyByKey.entrySet()) {
            String key = pdEntry.getKey();
            if (!recordMap.containsKey(key)) {
                List<TATimeAttendEntry> entries = pdEntry.getValue();
                TATimeAttendEntry first = entries.get(0);
                String currentEmpNo = first.getEmpNo();
                TAEmployee emp = empMap.get(currentEmpNo);
                String currentEmpName = emp != null && emp.getEmpName() != null ? emp.getEmpName() : ("Employee #" + currentEmpNo);
                String currentDeptName = (emp != null && emp.getDeptCode() != null) ? resolveDepartmentName(emp.getDeptCode()) : "Operations";

                String permStr = "-";
                String dutyStr = "-";
                boolean isDuty = false;
                for (TATimeAttendEntry e : entries) {
                    if ("P".equalsIgnoreCase(e.getTransactionType())) {
                        permStr = (e.getNoOfHrs() != null && !e.getNoOfHrs().trim().isEmpty()) ? (e.getNoOfHrs() + "h") : "Granted";
                    } else if ("C".equalsIgnoreCase(e.getTransactionType()) || "O".equalsIgnoreCase(e.getTransactionType())) {
                        dutyStr = (e.getNoOfHrs() != null && !e.getNoOfHrs().trim().isEmpty()) ? (e.getNoOfHrs() + "h") : "Out Duty";
                        isDuty = true;
                    }
                }

                AttendanceRecordItem item = new AttendanceRecordItem();
                item.setEmpNo(currentEmpNo);
                item.setEmpName(currentEmpName);
                item.setDeptName(currentDeptName);
                item.setAttendDate(first.getTransactionDate());
                item.setFormattedDate(df.format(first.getTransactionDate()));
                item.setDayName(dayFormat.format(first.getTransactionDate()));
                item.setInTime(first.getTransactionTime() != null ? tf.format(first.getTransactionTime()) : "-");
                item.setOutTime(first.getTransactionTimeTo() != null ? tf.format(first.getTransactionTimeTo()) : "-");
                item.setWorkHours("-");
                item.setTotalHours(0.0);
                item.setLateStr("-");
                item.setEarlyStr("-");
                item.setPermHours(permStr);
                item.setDutyHours(dutyStr);
                item.setOvertime("-");
                item.setStatus(isDuty ? "OUT DUTY" : "PERMISSION");
                recordMap.put(key, item);
            }
        }

        // 3. Supplement with approved & resumed leaves
        List<TALeaveApply> approvedLeaves = (targetEmpNo != null)
                ? leaveApplyRepository.findApprovedLeavesForPeriod(targetEmpNo, normalizedStart, normalizedEnd)
                : leaveApplyRepository.findAllApprovedLeavesForPeriod(normalizedStart, normalizedEnd);

        for (TALeaveApply leave : approvedLeaves) {
            String lEmpNo = leave.getEmpNo();
            if (lEmpNo == null) continue;
            TAEmployee emp = empMap.get(lEmpNo);
            String empName = emp != null && emp.getEmpName() != null ? emp.getEmpName() : ("Employee #" + lEmpNo);
            String deptName = (emp != null && emp.getDeptCode() != null)
                    ? resolveDepartmentName(emp.getDeptCode())
                    : "Operations";

            Date effectiveEnd = leave.getToDate();
            if ("APPROVED".equalsIgnoreCase(leave.getResumptionStatus())
                    && leave.getResumptionDate() != null
                    && leave.getResumptionDate().before(leave.getToDate())) {
                Calendar rCal = Calendar.getInstance();
                rCal.setTime(leave.getResumptionDate());
                rCal.add(Calendar.DAY_OF_MONTH, -1);
                effectiveEnd = rCal.getTime();
            }

            if (effectiveEnd.before(leave.getFromDate())) continue;

            Calendar lCal = Calendar.getInstance();
            lCal.setTime(leave.getFromDate().before(normalizedStart) ? normalizedStart : leave.getFromDate());
            Date lEnd = effectiveEnd.after(normalizedEnd) ? normalizedEnd : effectiveEnd;

            while (!lCal.getTime().after(lEnd)) {
                String dateKey = dateKeyFmt.format(lCal.getTime());
                String key = lEmpNo + "_" + dateKey;
                if (!recordMap.containsKey(key)) {
                    AttendanceRecordItem item = new AttendanceRecordItem();
                    item.setEmpNo(lEmpNo);
                    item.setEmpName(empName);
                    item.setDeptName(deptName);
                    item.setAttendDate(lCal.getTime());
                    item.setFormattedDate(df.format(lCal.getTime()));
                    item.setDayName(dayFormat.format(lCal.getTime()));
                    item.setInTime("-");
                    item.setOutTime("-");
                    item.setWorkHours("LEAVE");
                    item.setTotalHours(0.0);
                    item.setLateStr("-");
                    item.setEarlyStr("-");
                    item.setPermHours("-");
                    item.setDutyHours("-");
                    item.setOvertime("-");
                    item.setStatus("LEAVE (" + (leave.getLeaveType() != null && leave.getLeaveType().getLeaveCode() != null ? leave.getLeaveType().getLeaveCode() : "L") + ")");
                    item.setLeaveCode(leave.getLeaveType() != null ? leave.getLeaveType().getLeaveCode() : "LEAVE");
                    recordMap.put(key, item);
                }
                lCal.add(Calendar.DAY_OF_MONTH, 1);
            }
        }

        // 4. Filter by deptCode, locCode, jrsrInd if specified (QA-APP-03)
        List<AttendanceRecordItem> list = new ArrayList<>();
        for (AttendanceRecordItem item : recordMap.values()) {
            TAEmployee emp = empMap.get(item.getEmpNo());
            if (deptCode != null && (emp == null || !deptCode.equals(emp.getDeptCode()))) {
                continue;
            }
            if (locCode != null && (emp == null || !locCode.equals(emp.getLocCode()))) {
                continue;
            }
            if (cleanJrSr != null && (emp == null || !cleanJrSr.equalsIgnoreCase(emp.getJrsrInd()))) {
                continue;
            }
            list.add(item);
        }

        list.sort(Comparator.comparing(AttendanceRecordItem::getAttendDate).thenComparing(AttendanceRecordItem::getEmpNo));
        return list;
    }

    // Generate Employee Attendance Landscape PDF
    public byte[] generateAttendancePdf(String empNo, Date startDate, Date endDate) throws Exception {
        return generateAttendancePdf(empNo, null, null, null, startDate, endDate);
    }

    public byte[] generateAttendancePdf(String empNo, Integer deptCode, Integer locCode, String jrsrInd, Date startDate, Date endDate) throws Exception {
        String targetEmpNo = (empNo != null && !empNo.trim().isEmpty() && !"ALL".equalsIgnoreCase(empNo.trim())) ? empNo.trim() : null;
        Optional<TAEmployee> empOpt = targetEmpNo != null ? masterService.getEmployeeByEmpNo(targetEmpNo) : Optional.empty();
        TAEmployee emp = empOpt.orElse(null);
        List<AttendanceRecordItem> records = getUnifiedAttendanceRecords(targetEmpNo, deptCode, locCode, jrsrInd, startDate, endDate);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 20, 20, 20, 20); // Landscape
        PdfWriter.getInstance(document, out);

        document.open();

        // Header with Company Logo & Title
        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy");
        String periodSubTitle = "Period: " + df.format(startDate) + " to " + df.format(endDate);
        addReportHeaderWithLogo(document, "EMPLOYEE TIME & ATTENDANCE REPORT", periodSubTitle);

        // Employee Info
        PdfPTable info = new PdfPTable(4);
        info.setWidthPercentage(100);
        info.setWidths(new float[]{2.0f, 3.0f, 3.2f, 1.8f});
        info.setSpacingAfter(10);
        addTableCell(info, "Employee No: " + (targetEmpNo != null ? targetEmpNo : "ALL STAFF"), true);
        addTableCell(info, "Name: " + (emp != null ? emp.getEmpName() : "All Selected Employees"), true);
        String deptName = (emp != null && emp.getDeptCode() != null)
                ? resolveDepartmentName(emp.getDeptCode())
                : (deptCode != null ? resolveDepartmentName(deptCode) : "All Departments");
        addTableCell(info, "Dept: " + deptName, true);
        addTableCell(info, "Generated: " + df.format(new Date()), true);
        document.add(info);

        boolean showEmpCol = (targetEmpNo == null);
        int colCount = showEmpCol ? 12 : 11;
        PdfPTable table = new PdfPTable(colCount);
        table.setWidthPercentage(100);
        if (showEmpCol) {
            table.setWidths(new float[]{2.8f, 1.6f, 2.1f, 1.8f, 1.8f, 2.0f, 1.8f, 2.0f, 1.8f, 1.8f, 1.8f, 2.1f});
            addHeaderCell(table, "Employee");
        } else {
            table.setWidths(new float[]{1.8f, 2.3f, 2.0f, 2.0f, 2.2f, 2.0f, 2.4f, 2.0f, 1.9f, 1.9f, 2.3f});
        }

        addHeaderCell(table, "Day");
        addHeaderCell(table, "Date");
        addHeaderCell(table, "IN Time");
        addHeaderCell(table, "OUT Time");
        addHeaderCell(table, "Work Hours");
        addHeaderCell(table, "Late (Mins)");
        addHeaderCell(table, "Early Departure");
        addHeaderCell(table, "Permission");
        addHeaderCell(table, "Out Duty");
        addHeaderCell(table, "Overtime");
        addHeaderCell(table, "Status");

        if (records.isEmpty()) {
            PdfPCell emptyCell = new PdfPCell(new Phrase("No attendance or punch records found for this period.", FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 10, Color.DARK_GRAY)));
            emptyCell.setColspan(colCount);
            emptyCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            emptyCell.setPadding(15);
            table.addCell(emptyCell);
        } else {
            for (AttendanceRecordItem r : records) {
                if (showEmpCol) {
                    addTableCell(table, r.getEmpNo() + " - " + r.getEmpName(), false);
                }
                addTableCell(table, r.getDayName(), false);
                addTableCell(table, r.getFormattedDate(), false);
                addTableCell(table, r.getInTime(), false);
                addTableCell(table, r.getOutTime(), false);
                addTableCell(table, r.getWorkHours(), true);
                addTableCell(table, r.getLateStr(), false);
                addTableCell(table, r.getEarlyStr(), false);
                addTableCell(table, r.getPermHours(), false);
                addTableCell(table, r.getDutyHours(), false);
                addTableCell(table, r.getOvertime(), false);
                addTableCell(table, r.getStatus(), false);
            }
        }

        document.add(table);

        // Summary Statistics Box
        if (!records.isEmpty()) {
            long presentCount = records.stream().filter(r -> "PRESENT".equalsIgnoreCase(r.getStatus()) || "LATE".equalsIgnoreCase(r.getStatus())).count();
            long lateCount = records.stream().filter(r -> "LATE".equalsIgnoreCase(r.getStatus()) || (r.getLateMinutes() != null && r.getLateMinutes() > 0)).count();
            double totalHours = records.stream().mapToDouble(r -> r.getTotalHours() != null ? r.getTotalHours() : 0.0).sum();
            int totalOtMinutes = records.stream().mapToInt(r -> r.getOvertimeMinutes() != null ? r.getOvertimeMinutes() : 0).sum();

            PdfPTable statsTable = new PdfPTable(4);
            statsTable.setWidthPercentage(100);
            statsTable.setSpacingBefore(12);
            statsTable.setSpacingAfter(15);
            addTableCell(statsTable, "Days Present: " + presentCount, true);
            addTableCell(statsTable, "Late Occurrences: " + lateCount, true);
            addTableCell(statsTable, String.format("Total Work Hours: %.1f hrs", totalHours), true);
            addTableCell(statsTable, "Total Overtime: " + (totalOtMinutes > 0 ? formatMinutes(totalOtMinutes) : "-"), true);
            document.add(statsTable);
        }

        document.close();
        return out.toByteArray();
    }

    // Export Attendance Summary to Excel
    public byte[] exportAttendanceToExcel(String empNo, Date startDate, Date endDate) throws Exception {
        return exportAttendanceToExcel(empNo, null, null, null, startDate, endDate);
    }

    public byte[] exportAttendanceToExcel(String empNo, Integer deptCode, Integer locCode, String jrsrInd, Date startDate, Date endDate) throws Exception {
        String targetEmpNo = (empNo != null && !empNo.trim().isEmpty() && !"ALL".equalsIgnoreCase(empNo.trim())) ? empNo.trim() : null;
        List<AttendanceRecordItem> records = getUnifiedAttendanceRecords(targetEmpNo, deptCode, locCode, jrsrInd, startDate, endDate);
        Optional<TAEmployee> empOpt = targetEmpNo != null ? masterService.getEmployeeByEmpNo(targetEmpNo) : Optional.empty();
        TAEmployee emp = empOpt.orElse(null);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Attendance Report");

            // Header Style
            org.apache.poi.ss.usermodel.Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            CellStyle headerCellStyle = workbook.createCellStyle();
            headerCellStyle.setFont(headerFont);
            headerCellStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Title Row
            Row titleRow = sheet.createRow(0);
            org.apache.poi.ss.usermodel.Cell titleCell = titleRow.createCell(0);
            String excelDept = (emp != null && emp.getDeptCode() != null)
                    ? resolveDepartmentName(emp.getDeptCode())
                    : (deptCode != null ? resolveDepartmentName(deptCode) : "All Departments");
            titleCell.setCellValue("Time & Attendance Report - " + (emp != null ? emp.getEmpName() : (targetEmpNo != null ? targetEmpNo : "All Staff")) + " | Dept: " + excelDept);

            // Columns Header
            String[] columns = {"Emp No", "Employee Name", "Department", "Date", "Day", "IN Time", "OUT Time", "Work Hours", "Late (Mins)", "Early Departure", "Permission", "Out Duty", "Overtime", "Status"};
            Row headerRow = sheet.createRow(2);
            for (int i = 0; i < columns.length; i++) {
                org.apache.poi.ss.usermodel.Cell cell = headerRow.createCell(i);
                cell.setCellValue(columns[i]);
                cell.setCellStyle(headerCellStyle);
            }

            int rowIdx = 3;
            if (records.isEmpty()) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue("No attendance or punch records found for this period.");
            } else {
                for (AttendanceRecordItem r : records) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(r.getEmpNo());
                    row.createCell(1).setCellValue(r.getEmpName());
                    row.createCell(2).setCellValue(r.getDeptName());
                    row.createCell(3).setCellValue(r.getFormattedDate());
                    row.createCell(4).setCellValue(r.getDayName());
                    row.createCell(5).setCellValue(r.getInTime());
                    row.createCell(6).setCellValue(r.getOutTime());
                    row.createCell(7).setCellValue(r.getWorkHours());
                    row.createCell(8).setCellValue(r.getLateStr());
                    row.createCell(9).setCellValue(r.getEarlyStr());
                    row.createCell(10).setCellValue(r.getPermHours());
                    row.createCell(11).setCellValue(r.getDutyHours());
                    row.createCell(12).setCellValue(r.getOvertime());
                    row.createCell(13).setCellValue(r.getStatus());
                }
            }

            for (int i = 0; i < columns.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private void addReportHeaderWithLogo(Document document, String reportTitle, String subTitle) throws Exception {
        PdfPTable headerTable = new PdfPTable(3);
        headerTable.setWidthPercentage(100);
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

        Paragraph compName = new Paragraph("UNION OF AUTOMOBILE AGENTS - KUWAIT", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new Color(30, 58, 138)));
        compName.setAlignment(Element.ALIGN_CENTER);
        compName.setSpacingAfter(2);
        titleCell.addElement(compName);

        Paragraph titlePara = new Paragraph(reportTitle, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.DARK_GRAY));
        titlePara.setAlignment(Element.ALIGN_CENTER);
        titlePara.setSpacingAfter(2);
        titleCell.addElement(titlePara);

        if (subTitle != null && !subTitle.isEmpty()) {
            Paragraph subPara = new Paragraph(subTitle, FontFactory.getFont(FontFactory.HELVETICA, 9, Color.GRAY));
            subPara.setAlignment(Element.ALIGN_CENTER);
            titleCell.addElement(subPara);
        }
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

    private void addTableCell(PdfPTable table, String text, boolean isBold) {
        com.lowagie.text.Font font = isBold ? FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9) : FontFactory.getFont(FontFactory.HELVETICA, 9);
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setPadding(5);
        table.addCell(cell);
    }

    private void addHeaderCell(PdfPTable table, String text) {
        com.lowagie.text.Font font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(41, 128, 185));
        cell.setPadding(6);
        table.addCell(cell);
    }

    private String formatMinutes(Integer minutes) {
        if (minutes == null || minutes <= 0) return "0:00";
        int h = minutes / 60;
        int m = minutes % 60;
        return String.format("%d:%02d", h, m);
    }

    private int punchedMinutes(Date in, Date out) {
        return in == null || out == null || !out.after(in) ? 0 : (int) ((out.getTime() - in.getTime()) / 60_000);
    }

    public List<Map<String, Object>> getAttendanceEnquiryList(String empNo, Integer deptCode, Date fromDate, Date toDate) {
        return getAttendanceEnquiryList(empNo, deptCode, null, null, fromDate, toDate);
    }

    public List<Map<String, Object>> getAttendanceEnquiryList(String empNo, Integer deptCode, Integer locCode, String jrsrInd, Date fromDate, Date toDate) {
        List<AttendanceRecordItem> records = getUnifiedAttendanceRecords(empNo, deptCode, locCode, jrsrInd, fromDate, toDate);
        List<Map<String, Object>> result = new ArrayList<>();
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");

        for (AttendanceRecordItem r : records) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("empNo", r.getEmpNo());
            map.put("empName", r.getEmpName());
            map.put("deptName", r.getDeptName());
            map.put("attendDate", r.getAttendDate() != null ? df.format(r.getAttendDate()) : r.getFormattedDate());
            map.put("dayName", r.getDayName());
            map.put("inTime", r.getInTime());
            map.put("outTime", r.getOutTime());
            map.put("workHours", r.getWorkHours());
            map.put("totalHours", r.getTotalHours());
            map.put("lateMinutes", r.getLateMinutes());
            map.put("lateStr", r.getLateStr());
            map.put("earlyMinutes", r.getEarlyMinutes());
            map.put("earlyStr", r.getEarlyStr());
            map.put("permHours", r.getPermHours());
            map.put("dutyHours", r.getDutyHours());
            map.put("overtime", r.getOvertime());
            map.put("status", r.getStatus());
            map.put("leaveCode", r.getLeaveCode());
            result.add(map);
        }
        return result;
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

