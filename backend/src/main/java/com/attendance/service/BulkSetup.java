package com.attendance.service;

import com.attendance.dto.LeaveBalanceRequest;
import com.attendance.entity.TAShift;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service
public class BulkSetup {
    public enum Kind {
        OPENING("Employee No","Year","Opening days"),
        SHIFT("Employee No","Shift group","Effective from (YYYY-MM-DD)"),
        WORKFLOW("Employee No","Approver user IDs in order (comma separated)");

        final List<String> headers;
        Kind(String... headers) { this.headers=List.of(headers); }
    }
    public record Change(int row,String number,String name,String before,String after,String error) {}
    public record Preview(List<Change> rows,String token) {}
    private record Staff(int id,String number,String name) {}
    private record Plan(Preview preview,List<Runnable> saves) {}
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final LeaveWorkflowService workflow;
    private final LeaveService leave;
    private final MasterService master;
    private final ManualAudit audit;

    public BulkSetup(JdbcTemplate jdbc,ObjectMapper mapper,LeaveWorkflowService workflow,
                     LeaveService leave,MasterService master,ManualAudit audit) {
        this.jdbc=jdbc;
        this.mapper=mapper;
        this.workflow=workflow;
        this.leave=leave;
        this.master=master;
        this.audit=audit;
    }

    public byte[] template(Kind kind) throws IOException {
        try(var book=new XSSFWorkbook(); var out=new ByteArrayOutputStream()) {
            var sheet=book.createSheet(kind.name());
            var row=sheet.createRow(0);
            var heading=book.createCellStyle();
            heading.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            heading.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var font=book.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            heading.setFont(font);
            var text=book.createCellStyle();
            text.setDataFormat(book.createDataFormat().getFormat("@"));
            for(int i=0;i<kind.headers.size();i++){
                var cell=row.createCell(i);
                cell.setCellValue(kind.headers.get(i));
                cell.setCellStyle(heading);
                sheet.setDefaultColumnStyle(i,text);
                sheet.setColumnWidth(i,256*Math.max(22,kind.headers.get(i).length()+6));
            }
            sheet.createFreezePane(0,1);
            book.write(out);
            return out.toByteArray();
        }
    }

    static String value(Cell cell) {
        if(cell==null) return "";
        return switch(cell.getCellType()){
            case BLANK -> "";
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell) ? cell.getLocalDateTimeCellValue().toLocalDate().toString()
                    : BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            default -> throw new IllegalArgumentException("Use plain text or numbers, without formulas.");
        };
    }

    static Map<Integer,List<String>> parse(Kind kind,MultipartFile file) {
        if(file.isEmpty() || file.getSize()>2_000_000 || !Objects.toString(file.getOriginalFilename(),"").toLowerCase(Locale.ROOT).endsWith(".xlsx"))
            throw new IllegalArgumentException("Choose an XLSX workbook up to 2 MB.");
        var rows=new LinkedHashMap<Integer,List<String>>();
        try(var input=file.getInputStream(); var book=new XSSFWorkbook(input)){
            if(book.getNumberOfSheets()!=1 || book.isMacroEnabled() || !book.getExternalLinksTable().isEmpty())
                throw new IllegalArgumentException("Use the single-sheet template without external links.");
            Sheet sheet=book.getSheetAt(0);
            if(sheet.getLastRowNum()>200) throw new IllegalArgumentException("Import at most 200 rows at a time.");
            for(Row row:sheet){
                if(row.getZeroHeight()) throw new IllegalArgumentException("Unhide all rows before importing.");
                var fields=new ArrayList<String>();
                for(int i=0;i<kind.headers.size();i++) fields.add(value(row.getCell(i)));
                for(Cell cell:row) if(cell.getColumnIndex()>=kind.headers.size() && !value(cell).isBlank())
                    throw new IllegalArgumentException("Unexpected extra column.");
                if(fields.stream().anyMatch(v -> v.length()>1100)) throw new IllegalArgumentException("Cell value too long.");
                if(!fields.stream().allMatch(String::isBlank)) rows.put(row.getRowNum()+1,fields);
            }
        } catch(IllegalArgumentException e){throw e;}
        catch(Exception e){throw new IllegalArgumentException("Cannot read this workbook. Download a new template.");}
        if(!kind.headers.equals(rows.remove(1)) || rows.isEmpty())
            throw new IllegalArgumentException("Use the matching template and include at least one employee.");
        return rows;
    }

    @Transactional(readOnly=true)
    public Preview preview(Kind kind,MultipartFile file,String actor) {
        return plan(kind,parse(kind,file),actor,false).preview();
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public int apply(Kind kind,MultipartFile file,String token,String actor) {
        var plan=plan(kind,parse(kind,file),actor,true);
        if(plan.preview().token()==null || !plan.preview().token().equals(token))
            throw new IllegalArgumentException("The file or records changed. Preview again.");
        plan.saves().forEach(Runnable::run);
        audit.record("BULK_SETUP",kind.name(),"IMPORT",null,Map.of("count",plan.saves().size(),"preview",token,
                "employees",plan.preview().rows().stream().map(Change::number).toList()),"Confirmed Excel import");
        return plan.saves().size();
    }

    private Plan plan(Kind kind,Map<Integer,List<String>> input,String actor,boolean lock) {
        var people=new HashMap<Integer,Staff>();
        var counts=new TreeMap<Integer,Integer>();
        input.forEach((line,fields)->{
            var ids=jdbc.query("SELECT EmpSeq, EmpNo, EmpName FROM ta_employee WHERE EmpNo=? AND Status='A'",
                    (r,i)->new Staff(r.getInt(1),r.getString(2),r.getString(3)),fields.get(0));
            if(ids.size()==1){
                var person=ids.getFirst();
                people.put(line,person);
                counts.merge(person.id(),1,Integer::sum);
            }
        });
        if(lock) counts.keySet().forEach(workflow::lockEmployee);
        var choices=new TreeMap<String,LeaveWorkflowService.Approver>(String.CASE_INSENSITIVE_ORDER);
        if(kind==Kind.WORKFLOW) workflow.getApprovers().forEach(a->choices.put(a.userId(),a));
        var saves=new ArrayList<Runnable>();
        var changes=new ArrayList<Change>();
        var versions=new ArrayList<Object>();
        for(var row:input.entrySet()){
            var fields=row.getValue();
            var staff=people.get(row.getKey());
            String before="", after="";
            try {
                if(staff==null) throw new IllegalArgumentException("Unknown or inactive employee.");
                if(counts.get(staff.id())>1) throw new IllegalArgumentException("Duplicate employee.");
                if(fields.stream().anyMatch(String::isEmpty)) throw new IllegalArgumentException("Complete all columns.");
                versions.add(staff);
                switch(kind){
                    case OPENING -> {
                        int year=Integer.parseInt(fields.get(1));
                        if(year<1900 || year>9999 || !fields.get(2).matches("[0-9]{1,2}([.][0-9]{1,2})?"))
                            throw new IllegalArgumentException("Enter a valid year and opening days from 0 to 90.");
                        BigDecimal amount=new BigDecimal(fields.get(2));
                        if(amount.compareTo(BigDecimal.valueOf(90))>0) throw new IllegalArgumentException("Opening exceeds 90 days.");
                        int type=jdbc.queryForList("SELECT LEAVE_TYPE_ID FROM ta_leave_type WHERE LEAVE_CODE='ANNUAL' AND STATUS='A' ORDER BY LEAVE_TYPE_ID",
                                Integer.class).stream().findFirst().orElseThrow(()->new IllegalArgumentException("Annual leave unavailable."));
                        versions.add(type);
                        if(Boolean.TRUE.equals(jdbc.queryForObject("""
                                SELECT EXISTS(SELECT 1 FROM ta_leave_balance WHERE EMPSEQ=? AND LEAVE_TYPE_ID=?
                                   AND (LEAVE_YEAR=? OR (LEAVE_YEAR>? AND AUTO_CARRY=1)))
                                """,Boolean.class,staff.id(),type,year,year)))
                            throw new IllegalArgumentException("Existing opening or later automatic carry. Review individually.");
                        after=year+" · "+amount.toPlainString();
                        var draft=new LeaveBalanceRequest();
                        draft.setEmpNo(staff.number());
                        draft.setLeaveTypeId(type);
                        draft.setLeaveYear(year);
                        draft.setExpectedVersion(-1L);
                        draft.setOpeningBalance(amount);
                        draft.setRemarks("Excel opening balance");
                        saves.add(()->leave.saveOrUpdateBalance(draft,actor));
                    }
                    case WORKFLOW -> {
                        var chain=new ArrayList<String>();
                        Set<String> employees=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                        employees.add(staff.number());
                        for(String id:fields.get(1).split(",",-1)){
                            var choice=choices.get(id.trim());
                            if(choice==null || !employees.add(choice.empNo()) || chain.size()>=20)
                                throw new IllegalArgumentException("Invalid, duplicate or self approver.");
                            chain.add(choice.userId());
                            versions.add(choice);
                        }
                        before=String.join(" → ",workflow.getConfiguration(staff.id()));
                        after=String.join(" → ",chain);
                        saves.add(()->workflow.saveConfiguration(staff.id(),chain));
                    }
                    case SHIFT -> {
                        int group=Integer.parseInt(fields.get(1));
                        var day=LocalDate.parse(fields.get(2));
                        if(day.isBefore(LocalDate.of(1900,1,1)) || day.getYear()>9999)
                            throw new IllegalArgumentException("Invalid effective date.");
                        List<String> schedule=jdbc.query("""
                            SELECT CONCAT_WS(' / ', TIME_FORMAT(DATE1,'%H:%i'), TIME_FORMAT(DATE2,'%H:%i'),
                                TIME_FORMAT(DATE3,'%H:%i'), TIME_FORMAT(DATE4,'%H:%i'))
                            FROM ta_paramtr WHERE CNTRYCD=1 AND RECDID='SGRP' AND PARMCD=? AND STATUS='A'
                              AND DATE1 IS NOT NULL AND DATE2 IS NOT NULL AND ((DATE3 IS NULL)=(DATE4 IS NULL))
                            """+(lock?" FOR SHARE":""),(r,i)->r.getString(1),Integer.toString(group));
                        if(schedule.size()!=1) throw new IllegalArgumentException("Choose a shift group with configured times.");
                        var active=jdbc.queryForList("SELECT * FROM ta_shift WHERE EMPNO=?"+(lock?" FOR UPDATE":""),staff.number());
                        versions.add(active);
                        if(active.size()>1) throw new IllegalArgumentException("Multiple shifts require individual review.");
                        var shift=master.getShiftByEmpNo(staff.number()).orElseGet(TAShift::new);
                        if(shift.getShiftId()!=null){
                            LocalDate start=shift.getEffectiveFrom()==null?null:HolidayService.calendarDate(shift.getEffectiveFrom());
                            if(start!=null && day.isBefore(start)) throw new IllegalArgumentException("Effective date cannot precede the current shift.");
                            before=shift.getShiftGrp()+" · "+shift.getShift1FromStr()+" / "+shift.getShift1ToStr()
                                    +(shift.getShift2From()==null?"":" / "+shift.getShift2FromStr()+" / "+shift.getShift2ToStr())
                                    +(start==null?"":" · "+start);
                        }
                        after=group+" · "+schedule.getFirst()+" · "+day;
                        saves.add(()->master.assignGroup(shift,staff.number(),group,day));
                    }
                }
                if(before.equals(after)) throw new IllegalArgumentException("No change.");
                changes.add(new Change(row.getKey(),staff.number(),staff.name(),before,after,null));
            } catch(NumberFormatException | DateTimeException e){
                changes.add(new Change(row.getKey(),fields.getFirst(),"","","","Invalid number or date."));
            } catch(IllegalArgumentException e){
                changes.add(new Change(row.getKey(),fields.getFirst(),staff==null?"":staff.name(),before,after,e.getMessage()));
            }
        }
        String token=changes.stream().anyMatch(c->c.error()!=null) ? null :
                MonthSignoff.digest(mapper,List.of(actor,kind,input,changes,versions));
        return new Plan(new Preview(changes,token),saves);
    }
}
