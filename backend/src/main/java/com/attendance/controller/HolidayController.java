package com.attendance.controller;

import com.attendance.service.HolidayService;
import com.attendance.service.HolidayService.Holiday;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
public class HolidayController {
    private final HolidayService holidays;

    public HolidayController(HolidayService holidays) {
        this.holidays = holidays;
    }

    @GetMapping("/api/leave/holiday-dates")
    public List<LocalDate> dates() {
        return holidays.dates();
    }

    @GetMapping("/api/masters/holidays")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Holiday> list() {
        return holidays.list();
    }

    @PostMapping("/api/masters/holidays")
    @PreAuthorize("hasRole('ADMIN')")
    public Holiday create(@RequestBody Holiday holiday) {
        return holidays.save(null, holiday);
    }

    @PutMapping("/api/masters/holidays/{date}")
    @PreAuthorize("hasRole('ADMIN')")
    public Holiday update(@PathVariable LocalDate date, @RequestBody Holiday holiday) {
        return holidays.save(date, holiday);
    }

    @DeleteMapping("/api/masters/holidays/{date}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> remove(@PathVariable LocalDate date) {
        holidays.remove(date);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidHoliday(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }
}
