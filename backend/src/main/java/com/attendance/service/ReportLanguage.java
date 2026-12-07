package com.attendance.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.FontSelector;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.core.io.ClassPathResource;

import java.awt.Color;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import static java.util.Map.entry;

record ReportLanguage(boolean arabic) {
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT);
    private static final Map<String, String> AR = Map.ofEntries(
            entry("UNION OF AUTOMOBILE AGENTS - KUWAIT", "اتحاد وكلاء السيارات - الكويت"),
            entry("LEAVE APPLICATION FORM", "نموذج طلب إجازة"),
            entry("Doc No:", "رقم المستند:"), entry("Date:", "التاريخ:"),
            entry("Employee No:", "رقم الموظف:"), entry("Employee Name:", "اسم الموظف:"),
            entry("Department:", "القسم:"), entry("Leave Type:", "نوع الإجازة:"), entry("Status:", "الحالة:"),
            entry("From Date:", "من تاريخ:"), entry("To Date:", "إلى تاريخ:"),
            entry("Total Days:", "إجمالي الأيام:"), entry("Actual Days Used:", "الأيام المستخدمة فعليًا:"),
            entry("Duty Resumption Date:", "تاريخ مباشرة العمل:"), entry("Half Day:", "نصف يوم:"),
            entry("Reason:", "السبب:"), entry("Contact Phone:", "هاتف التواصل:"),
            entry("Day(s)", "يوم"), entry("Yes", "نعم"), entry("No", "لا"), entry("N/A", "غير متاح"),
            entry("AM", "صباحًا"), entry("PM", "مساءً"), entry("NONE", "لا يوجد"),
            entry("Approval Workflow History", "سجل مسار الاعتماد"),
            entry("Action", "الإجراء"), entry("Performed By", "بواسطة"), entry("Comments", "الملاحظات"),
            entry("Employee Signature", "توقيع الموظف"), entry("Manager Approval", "اعتماد المدير"),
            entry("HR Stamp & Date", "ختم الموارد البشرية والتاريخ"),
            entry("APPROVED", "معتمد"), entry("PENDING", "قيد الاعتماد"), entry("REJECTED", "مرفوض"),
            entry("CANCELLED", "ملغى"), entry("SUBMITTED", "تم الإرسال"),
            entry("RESUMED", "تمت المباشرة"), entry("SUBMIT", "إرسال الطلب"),
            entry("APPROVE", "اعتماد"), entry("STEP_APPROVE", "اعتماد مرحلة"), entry("REJECT", "رفض"),
            entry("RESUMPTION_SUBMIT", "إرسال طلب المباشرة"), entry("RESUMPTION_STEP", "اعتماد مرحلة المباشرة"),
            entry("RESUMPTION_APPROVE", "اعتماد المباشرة"), entry("RESUMPTION_REJECT", "رفض المباشرة"), entry("RESUMPTION_SUBMITTED", "تم إرسال طلب المباشرة"),
            entry("RESUMPTION_APPROVED", "تم اعتماد المباشرة"), entry("RESUMPTION_REJECTED", "تم رفض المباشرة"),
            entry("Annual Leave", "إجازة سنوية"), entry("Sick Leave", "إجازة مرضية"),
            entry("Unpaid Leave", "إجازة دون راتب"), entry("Maternity Leave", "إجازة أمومة"),
            entry("Compassionate Leave", "إجازة وفاة"), entry("Annual", "سنوية"),
            entry("Time & Attendance | Shortage Report", "الحضور والانصراف | تقرير نقص الساعات"),
            entry("Time & Attendance | Detail Report", "الحضور والانصراف | التقرير التفصيلي"),
            entry("No records match the selected period and filters.", "لا توجد سجلات تطابق الفترة وعوامل التصفية."),
            entry("Report totals", "إجماليات التقرير"), entry("Detail", "التفاصيل"), entry("to", "إلى"),
            entry("Date", "التاريخ"), entry("Shift", "الوردية"), entry("In", "الدخول"), entry("Out", "الخروج"),
            entry("In location", "موقع الدخول"), entry("Out location", "موقع الخروج"),
            entry("Scheduled", "المجدول"), entry("Attended", "الحضور"), entry("Late", "التأخير"),
            entry("Authorized", "المصرّح به"), entry("Shortage", "النقص"), entry("Status", "الحالة"),
            entry("Employee No", "رقم الموظف"), entry("Employee", "الموظف"), entry("Company", "الشركة"),
            entry("Department", "القسم"), entry("Job title", "المسمى الوظيفي"), entry("Grade", "الفئة"),
            entry("Junior", "مبتدئ"), entry("Senior", "أقدم"),
            entry("Holiday", "عطلة رسمية"), entry("Weekly holiday", "عطلة أسبوعية"),
            entry("Rest day", "راحة أسبوعية"), entry("Half-day leave", "إجازة نصف يوم"),
            entry("Leave", "إجازة"), entry("No shift", "لا توجد وردية"),
            entry("Missing punch", "بصمة مفقودة"), entry("Absent", "غائب"), entry("Complete", "مكتمل")
    );

    static ReportLanguage from(String code) {
        return new ReportLanguage("ar".equalsIgnoreCase(code));
    }

    String label(String text) {
        return arabic ? AR.getOrDefault(text, text) : text;
    }

    String status(String text) {
        if (!arabic || text == null) return text;
        for (String delimiter : new String[]{": ", " · "}) {
            int separator = text.indexOf(delimiter);
            if (separator > 0) {
                return label(text.substring(0, separator)) + delimiter
                        + label(text.substring(separator + delimiter.length()));
            }
        }
        return label(text);
    }

    String date(LocalDate date) {
        return arabic ? DISPLAY_DATE.format(date) : date.toString();
    }

    String leaveAction(String action) {
        if (action == null || arabic) return status(action);
        return switch (action) {
            case "SUBMIT" -> "Submitted";
            case "APPROVE", "APPROVED" -> "Approved";
            case "REJECT", "REJECTED" -> "Rejected";
            case "STEP_APPROVE" -> "Level approved";
            case "RESUMPTION_SUBMIT" -> "Resumption submitted";
            case "RESUMPTION_STEP" -> "Resumption level approved";
            case "RESUMPTION_APPROVE" -> "Resumption approved";
            case "RESUMPTION_REJECT" -> "Resumption rejected";
            default -> action;
        };
    }

    String leaveComment(String action, String text) {
        if (text == null) return "-";
        if (!arabic || action == null) return text;
        if (text.equals("Approved and forwarded to the next level.")) {
            return "تم الاعتماد والإحالة إلى المستوى التالي.";
        }
        return switch (action) {
            case "SUBMIT" -> replacePrefix(text, "Leave applied by ", "قدّم طلب الإجازة ");
            case "APPROVE" -> replacePrefix(text, "APPROVE by ", "اعتمد الطلب ");
            case "REJECT" -> replacePrefix(text, "REJECT by ", "رفض الطلب ");
            case "RESUMPTION_SUBMIT" -> replacePrefix(text, "Resumption submitted for ", "تم إرسال طلب المباشرة ليوم ")
                    .replace(". Remarks: ", ". الملاحظات: ")
                    .replace(". الملاحظات: Duty resumed", ". الملاحظات: تمت مباشرة العمل");
            case "RESUMPTION_APPROVE" -> replacePrefix(text, "APPROVE resumption by ", "اعتمد المباشرة ");
            case "RESUMPTION_REJECT" -> replacePrefix(text, "REJECT resumption by ", "رفض المباشرة ");
            default -> text;
        };
    }

    private String replacePrefix(String text, String prefix, String replacement) {
        return text.startsWith(prefix) ? replacement + text.substring(prefix.length()) : text;
    }

    Locale locale() {
        return arabic ? Locale.forLanguageTag("ar-KW") : Locale.ENGLISH;
    }

    String shortage(int minutes) {
        String hours = LiveAttendanceReport.hours(minutes);
        return arabic ? hours.replace(":", " س ") + " د" : hours.replace(":", " h ") + " min";
    }

    void setTableDirection(PdfPTable table) {
        if (arabic) table.setRunDirection(PdfWriter.RUN_DIRECTION_RTL);
    }

    float[] columnWidths(float... widths) {
        if (arabic) {
            for (int first = 0, last = widths.length - 1; first < last; first++, last--) {
                float width = widths[first];
                widths[first] = widths[last];
                widths[last] = width;
            }
        }
        return widths;
    }

    PdfPCell cell(String text, int size, boolean bold, Color color) {
        String value = text == null ? "-" : text;
        boolean rightToLeft = hasArabic(value);
        Font latin = latinFont(size, bold, color);
        Phrase phrase;
        if (rightToLeft) {
            FontSelector selector = new FontSelector();
            selector.addFont(latin);
            selector.addFont(new Font(EmbeddedArabic.FONT, size, bold ? Font.BOLD : Font.NORMAL, color));
            phrase = selector.process(value);
        } else {
            phrase = new Phrase(value, latin);
        }
        PdfPCell cell = new PdfPCell(phrase);
        cell.setRunDirection(rightToLeft ? PdfWriter.RUN_DIRECTION_RTL : PdfWriter.RUN_DIRECTION_LTR);
        // OpenPDF mirrors text alignment for RTL columns.
        cell.setHorizontalAlignment(arabic && !rightToLeft ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
        return cell;
    }

    void paragraph(Document document, String text, int size, boolean bold, Color color,
            float before, float after, boolean keepTogether) throws Exception {
        if (text.isBlank()) return;
        if (arabic || hasArabic(text)) {
            PdfPTable line = new PdfPTable(1);
            line.setWidthPercentage(100);
            line.setSpacingBefore(before);
            line.setSpacingAfter(after);
            line.setKeepTogether(keepTogether);
            line.addCell(plainCell(text, size, bold, color, Element.ALIGN_RIGHT));
            document.add(line);
        } else {
            Paragraph paragraph = new Paragraph(text, latinFont(size, bold, color));
            paragraph.setSpacingBefore(before);
            paragraph.setSpacingAfter(after);
            paragraph.setKeepTogether(keepTogether);
            document.add(paragraph);
        }
    }

    PdfPCell plainCell(String text, int size, boolean bold, Color color, int alignment) {
        PdfPCell cell = cell(text, size, bold, color);
        cell.setHorizontalAlignment(alignment == Element.ALIGN_RIGHT && hasArabic(text) ? Element.ALIGN_LEFT : alignment);
        cell.setPadding(0);
        cell.setBorder(Rectangle.NO_BORDER);
        return cell;
    }

    private Font latinFont(int size, boolean bold, Color color) {
        return FontFactory.getFont(bold ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA, size, color);
    }

    private static boolean hasArabic(String text) {
        return text.codePoints().anyMatch(code -> Character.UnicodeScript.of(code) == Character.UnicodeScript.ARABIC);
    }

    private static class EmbeddedArabic {
        private static final BaseFont FONT = load();

        private static BaseFont load() {
            String file = "NotoSansArabic-Regular.ttf";
            try (var input = new ClassPathResource(file).getInputStream()) {
                return BaseFont.createFont(file, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, input.readAllBytes(), null);
            } catch (Exception ex) {
                throw new IllegalStateException("Could not load the Arabic report font", ex);
            }
        }
    }
}
