package com.attendance.controller;

import com.attendance.service.AuditLogQuery;
import com.attendance.service.AuditLogQuery.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
public class AuditLogController {
    private final AuditLogQuery query;

    public AuditLogController(AuditLogQuery query) {
        this.query = query;
    }

    @GetMapping
    public ResponseEntity<Page> search(
            @RequestParam(defaultValue = "") String employee,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "") String type,
            @RequestParam(defaultValue = "") String action,
            @RequestParam(required = false) Long beforeId) {
        if ((from != null && to != null && from.isAfter(to)) || employee.length() > 45
                || type.length() > 40 || action.length() > 24 || (beforeId != null && beforeId <= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid audit filters.");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(query.search(employee.trim(), from, to, type, action, beforeId));
    }
}
