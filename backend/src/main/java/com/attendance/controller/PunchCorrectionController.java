package com.attendance.controller;

import com.attendance.security.UserPrincipal;
import com.attendance.service.PunchCorrectionService;
import com.attendance.service.PunchCorrectionService.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/attendance/punch-corrections")
public class PunchCorrectionController {
    private final PunchCorrectionService corrections;

    public PunchCorrectionController(PunchCorrectionService corrections) {
        this.corrections = corrections;
    }

    @GetMapping
    public List<Request> mine(@AuthenticationPrincipal UserPrincipal user) { return corrections.mine(user); }

    @PostMapping
    public Request submit(@AuthenticationPrincipal UserPrincipal user, @RequestBody Draft draft) { return corrections.submit(user, draft); }

    @GetMapping("/queue")
    public List<Request> queue(@AuthenticationPrincipal UserPrincipal user) { return corrections.queue(user); }

    @PutMapping("/{id}/decision")
    public Request decide(@AuthenticationPrincipal UserPrincipal user, @PathVariable long id, @RequestBody Decision decision) {
        return corrections.decide(user, id, decision);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }
}
