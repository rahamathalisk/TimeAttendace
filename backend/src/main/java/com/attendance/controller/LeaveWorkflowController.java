package com.attendance.controller;

import com.attendance.service.LeaveWorkflowService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/leave/workflow")
@PreAuthorize("hasRole('ADMIN')")
public class LeaveWorkflowController {
    private final LeaveWorkflowService workflow;

    public record Configuration(List<String> approverUserIds) {}

    public LeaveWorkflowController(LeaveWorkflowService workflow) {
        this.workflow = workflow;
    }

    @GetMapping("/approvers")
    public List<LeaveWorkflowService.Approver> getApprovers() {
        return workflow.getApprovers();
    }

    @GetMapping("/employees/{empSeq}")
    public Configuration getConfiguration(@PathVariable int empSeq) {
        return new Configuration(workflow.getConfiguration(empSeq));
    }

    @PutMapping("/employees/{empSeq}")
    public ResponseEntity<?> saveConfiguration(@PathVariable int empSeq, @RequestBody Configuration config) {
        try {
            return ResponseEntity.ok(new Configuration(workflow.saveConfiguration(empSeq, config.approverUserIds())));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }
}
