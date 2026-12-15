package com.attendance.controller;

import com.attendance.security.UserPrincipal;
import com.attendance.service.*;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@RestController
@RequestMapping("/api/review")
public class ReviewController {
    private final BulkSetup imports;
    private final MonthSignoff monthly;
    private final ApprovalCover approvals;

    public ReviewController(BulkSetup imports, MonthSignoff monthly, ApprovalCover approvals) {
        this.imports=imports;
        this.monthly=monthly;
        this.approvals=approvals;
    }

    private void admin(UserPrincipal user) {
        if(user==null || !user.isAdminRole()) throw new AccessDeniedException("Administrator access required.");
    }

    @GetMapping("/approvals")
    public List<ApprovalCover.Task> pending(@AuthenticationPrincipal UserPrincipal user) {
        admin(user);
        return approvals.tasks();
    }

    @PostMapping("/approvals")
    public ApprovalCover.Task change(@AuthenticationPrincipal UserPrincipal user,@RequestBody ApprovalCover.Change request) {
        admin(user);
        return approvals.change(request);
    }

    @GetMapping("/month")
    public MonthSignoff.Summary review(@AuthenticationPrincipal UserPrincipal user,@RequestParam String month) {
        admin(user);
        return monthly.preview(month);
    }

    @PostMapping("/month")
    public MonthSignoff.Signature sign(@AuthenticationPrincipal UserPrincipal user,@RequestBody MonthSignoff.Decision request) {
        admin(user);
        return monthly.decide(user,request);
    }

    @GetMapping("/month/export")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal UserPrincipal user,@RequestParam String month,
            @RequestParam String reference,@RequestParam(defaultValue="en") String lang) throws Exception {
        admin(user);
        var result=monthly.export(month,reference,lang);
        return workbook(result.name(),result.bytes());
    }

    @GetMapping("/bulk/template")
    public ResponseEntity<byte[]> template(@AuthenticationPrincipal UserPrincipal user,@RequestParam BulkSetup.Kind kind)
            throws java.io.IOException {
        admin(user);
        return workbook(kind.name()+".xlsx",imports.template(kind));
    }

    @PostMapping("/bulk/preview")
    public BulkSetup.Preview preview(@AuthenticationPrincipal UserPrincipal user,@RequestParam BulkSetup.Kind kind,
                                    @RequestParam MultipartFile file) {
        admin(user);
        return imports.preview(kind,file,user.getUsername());
    }

    @PostMapping("/bulk/apply")
    public Map<String,Integer> apply(@AuthenticationPrincipal UserPrincipal user,@RequestParam BulkSetup.Kind kind,
                                    @RequestParam MultipartFile file,@RequestParam String token) {
        admin(user);
        return Map.of("processed",imports.apply(kind,file,token,user.getUsername()));
    }

    private ResponseEntity<byte[]> workbook(String name, byte[] bytes) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(name).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> badInput(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message",Objects.toString(ex.getMessage(),"Invalid input.")));
    }

    @ExceptionHandler({org.springframework.dao.ConcurrencyFailureException.class,org.springframework.dao.DuplicateKeyException.class})
    ResponseEntity<?> conflict() {
        return ResponseEntity.status(409).body(Map.of("message","The records changed. Refresh and review again."));
    }
}
