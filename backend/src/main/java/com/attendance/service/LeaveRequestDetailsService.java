package com.attendance.service;

import com.attendance.dto.LeaveApplyRequest;
import com.attendance.entity.TALeaveApply;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class LeaveRequestDetailsService {
    public static final int MAX_ATTACHMENT_BYTES = 5 * 1024 * 1024;
    private final JdbcTemplate jdbc;
    private final LeaveWorkflowService workflow;

    public LeaveRequestDetailsService(JdbcTemplate jdbc, LeaveWorkflowService workflow) {
        this.jdbc = jdbc;
        this.workflow = workflow;
    }

    public record Delegate(String empNo, String name) {}
    public record EmployeeDetails(String empNo, String name, String nameAr, LocalDate joiningDate, String grade,
                                  String title, String department, String location, String email, String mobile,
                                  List<Delegate> delegates, List<LeaveWorkflowService.ApprovalLevel> approvalChain) {}
    public record EmployeeSummary(String empNo, String name, String nameAr, String grade, String title,
                                  String department, String location) {}
    private record EmployeeContext(EmployeeSummary summary, int employeeId, LocalDate joiningDate,
                                   String email, String mobile, Object departmentCode) {}
    public record RequestSummary(int documentNo, String leaveName, String leaveNameAr, String status, String reason,
                                 LocalDate fromDate, LocalDate toDate, LocalDate lastWorkingDay,
                                 LocalDate expectedResumptionDate, long weeklyHolidays, long officialHolidays,
                                 BigDecimal paidDays, BigDecimal unpaidDays, BigDecimal requestedDays,
                                 BigDecimal entitlement, BigDecimal usedDays, BigDecimal pendingDays,
                                 BigDecimal availableDays, LocalDate actualResumptionDate, String resumptionStatus,
                                 String resumptionRemarks) {}
    public record Details(Integer extensionDocumentNo, boolean travellingAbroad, String email, String mobile,
                          String address, String phone, String delegate, String comments, String attachmentName,
                          EmployeeSummary employee, RequestSummary summary) {}
    public record Attachment(String name, String type, byte[] bytes) {}

    public EmployeeDetails employeeDetails(String employeeNo) {
        EmployeeContext context = findEmployee(employeeNo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee not found."));
        EmployeeSummary employee = context.summary();
        return new EmployeeDetails(employee.empNo(), employee.name(), employee.nameAr(), context.joiningDate(),
                employee.grade(), employee.title(), employee.department(), employee.location(),
                context.email(), context.mobile(), delegates(context.departmentCode(), employeeNo),
                workflow.getApprovalChain(context.employeeId()));
    }

    private Optional<EmployeeContext> findEmployee(String employeeNo) {
        return jdbc.query("""
                SELECT e.EmpSeq, e.EmpNo, e.EmpName, e.ArEmpName,
                       CASE WHEN YEAR(e.Doj) = 0 THEN NULL ELSE e.Doj END AS Doj,
                       e.JrsrInd, e.Email, e.Mobile, e.DeptCode,
                       d.DeptName, l.LocDesc,
                       COALESCE((SELECT DesgDesc FROM tav_desig WHERE DesgCode = e.DesigCode LIMIT 1), e.DesigCode) AS title
                FROM ta_employee e
                LEFT JOIN ta_department d ON d.DeptCode = e.DeptCode
                LEFT JOIN ta_location l ON l.LocCode = e.LocCode
                WHERE e.EmpNo = ? LIMIT 1
                """, (row, index) -> new EmployeeContext(new EmployeeSummary(row.getString("EmpNo"),
                row.getString("EmpName"), row.getString("ArEmpName"), row.getString("JrsrInd"),
                row.getString("title"), row.getString("DeptName"), row.getString("LocDesc")), row.getInt("EmpSeq"),
                row.getObject("Doj", LocalDate.class), row.getString("Email"), row.getString("Mobile"),
                row.getObject("DeptCode")), employeeNo).stream().findFirst();
    }

    private List<Delegate> delegates(Object department, String employeeNo) {
        return jdbc.query("""
                SELECT EmpNo, EmpName FROM ta_employee
                WHERE DeptCode <=> ? AND EmpNo <> ? AND Status = 'A' ORDER BY EmpName, EmpNo
                """, (row, index) -> new Delegate(row.getString(1), row.getString(2)), department, employeeNo);
    }

    void save(TALeaveApply app, LeaveApplyRequest req, Integer department, MultipartFile file) {
        String email = limited(req.getContactEmail(), 254);
        String mobile = limited(req.getContactMobile(), 25);
        String comments = limited(req.getComments(), 1000);
        String delegate = limited(req.getDelegateEmpNo(), 10);
        if (delegate != null && delegates(department, app.getEmpNo()).stream().noneMatch(person -> person.empNo().equals(delegate))) {
            throw new IllegalArgumentException("Select an active delegate in the employee's department.");
        }
        Attachment attachment = readAttachment(file);
        if (req.getExtensionOf() == null && !req.isTravellingAbroad() && email == null && mobile == null
                && delegate == null && comments == null && attachment == null) return;

        jdbc.update("""
                INSERT INTO ta_leave_request_details
                    (leave_app_id, extension_of, travelling_abroad, contact_email, contact_mobile,
                     delegate_emp_no, comments, attachment_name, attachment_type, attachment_bytes)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, app.getLeaveAppId(), req.getExtensionOf(), req.isTravellingAbroad(), email, mobile,
                delegate, comments, attachment == null ? null : attachment.name(),
                attachment == null ? null : attachment.type(), attachment == null ? null : attachment.bytes());
        if (attachment != null) app.setAttachmentName(attachment.name());
    }

    EmployeeSummary employeeSummary(TALeaveApply app) {
        return findEmployee(app.getEmpNo()).map(EmployeeContext::summary)
                .orElseGet(() -> new EmployeeSummary(app.getEmpNo(), app.getEmpName(), null, null, null,
                        app.getDeptName(), null));
    }

    Details details(TALeaveApply app, RequestSummary summary) {
        EmployeeSummary employee = employeeSummary(app);
        return jdbc.query("""
                SELECT original.DOCNO, r.travelling_abroad, r.contact_email, r.contact_mobile,
                       COALESCE(delegate.EmpName, r.delegate_emp_no), r.comments, r.attachment_name
                FROM ta_leave_request_details r
                LEFT JOIN ta_leave_apply original ON original.LEAVE_APP_ID = r.extension_of
                LEFT JOIN ta_employee delegate ON delegate.EmpNo = r.delegate_emp_no
                WHERE r.leave_app_id = ? LIMIT 1
                """, (row, index) -> new Details(row.getObject(1, Integer.class), row.getBoolean(2), row.getString(3),
                row.getString(4), app.getContactAddress(), app.getContactPhone(), row.getString(5), row.getString(6),
                row.getString(7), employee, summary), app.getLeaveAppId()).stream().findFirst()
                .orElseGet(() -> new Details(null, false, null, null, app.getContactAddress(),
                        app.getContactPhone(), null, null, null, employee, summary));
    }

    public Attachment attachment(int id) {
        return jdbc.query("""
                SELECT attachment_name, attachment_type, attachment_bytes FROM ta_leave_request_details
                WHERE leave_app_id = ? AND attachment_bytes IS NOT NULL
                """, (row, index) -> new Attachment(row.getString(1), row.getString(2), row.getBytes(3)), id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found."));
    }

    static String limited(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String text = value.strip();
        if (text.length() > max) throw new IllegalArgumentException("A leave request field exceeds its maximum length.");
        return text;
    }

    private static Attachment readAttachment(MultipartFile file) {
        if (file == null || file.isEmpty()) return null;
        if (file.getSize() > MAX_ATTACHMENT_BYTES) throw new IllegalArgumentException("Choose an attachment up to 5 MB.");
        try {
            byte[] data = file.getBytes();
            String type = startsWith(data, 0x25, 0x50, 0x44, 0x46, 0x2d) ? "application/pdf"
                    : startsWith(data, 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a) ? "image/png"
                    : startsWith(data, 0xff, 0xd8, 0xff) ? "image/jpeg" : null;
            if (type == null) throw new IllegalArgumentException("Choose a PDF, JPEG or PNG attachment.");
            String name = file.getOriginalFilename();
            if (name == null) name = "attachment";
            name = name.replace('\\', '/');
            name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").strip();
            if (name.isEmpty()) name = "attachment";
            return new Attachment(limited(name, 255), type, data);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not read the attachment.", ex);
        }
    }

    private static boolean startsWith(byte[] data, int... prefix) {
        if (data.length < prefix.length) return false;
        for (int index = 0; index < prefix.length; index++) {
            if (Byte.toUnsignedInt(data[index]) != prefix[index]) return false;
        }
        return true;
    }
}
