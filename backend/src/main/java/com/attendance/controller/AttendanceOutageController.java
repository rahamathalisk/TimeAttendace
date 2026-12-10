package com.attendance.controller;

import com.attendance.service.AttendanceOutageService;
import com.attendance.service.AttendanceOutageService.Draft;
import com.attendance.service.AttendanceOutageService.Outage;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/attendance/outages")
@PreAuthorize("hasRole('ADMIN')")
public class AttendanceOutageController {
    private final AttendanceOutageService outages;

    public AttendanceOutageController(AttendanceOutageService outages) {
        this.outages = outages;
    }

    @GetMapping
    public List<Outage> list() { return outages.list(); }

    @PostMapping
    public Outage create(@RequestBody Draft draft) { return outages.save(null, draft); }

    @PutMapping("/{id}")
    public Outage update(@PathVariable long id, @RequestBody Draft draft) { return outages.save(id, draft); }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remove(@PathVariable long id) {
        outages.remove(id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidOutage(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }
}
