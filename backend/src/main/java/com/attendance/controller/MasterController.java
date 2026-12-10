package com.attendance.controller;

import com.attendance.entity.*;
import com.attendance.security.UserPrincipal;
import com.attendance.service.MasterService;
import jakarta.persistence.EntityExistsException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/masters")
public class MasterController {

    @Autowired
    private MasterService masterService;

    private boolean isAdmin(UserPrincipal user) {
        return user != null && user.getRole() != null && user.getRole() == 2;
    }

    private ResponseEntity<?> forbiddenResponse() {
        return ResponseEntity.status(403).body(Map.of("message", "Access denied: Administrator privileges required."));
    }

    // Companies
    @GetMapping("/companies")
    public List<TACompany> getCompanies() {
        return masterService.getCompanies();
    }

    @PostMapping("/companies")
    public ResponseEntity<?> saveCompany(@RequestBody TACompany company, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        return ResponseEntity.ok(masterService.saveCompany(company));
    }

    @DeleteMapping("/companies/{compCd}")
    public ResponseEntity<?> deleteCompany(@PathVariable Integer compCd, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        masterService.deleteCompany(compCd);
        return ResponseEntity.ok().build();
    }

    // Departments
    @GetMapping("/departments")
    public List<TADepartment> getDepartments() {
        return masterService.getDepartments();
    }

    @PostMapping("/departments")
    public ResponseEntity<?> saveDepartment(@RequestBody TADepartment department, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        return ResponseEntity.ok(masterService.saveDepartment(department));
    }

    @DeleteMapping("/departments/{deptCode}")
    public ResponseEntity<?> deleteDepartment(@PathVariable Integer deptCode, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        masterService.deleteDepartment(deptCode);
        return ResponseEntity.ok().build();
    }

    // Locations
    @GetMapping("/locations")
    public List<TALocation> getLocations() {
        return masterService.getLocations();
    }

    @PostMapping("/locations")
    public ResponseEntity<?> saveLocation(@RequestBody TALocation location, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        return ResponseEntity.ok(masterService.saveLocation(location));
    }

    @DeleteMapping("/locations/{locCode}")
    public ResponseEntity<?> deleteLocation(@PathVariable Integer locCode, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        masterService.deleteLocation(locCode);
        return ResponseEntity.ok().build();
    }

    // Dept Locations
    @GetMapping("/dept-locations")
    public List<TADeptLocation> getDeptLocations(
            @RequestParam(required = false) Integer deptCode,
            @RequestParam(required = false) Integer locCode,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @AuthenticationPrincipal UserPrincipal user) {
        return masterService.getDeptLocations(deptCode, locCode, includeInactive && isAdmin(user));
    }

    @PostMapping("/dept-locations")
    public ResponseEntity<?> saveDeptLocation(@RequestBody TADeptLocation deptLocation, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        try {
            return ResponseEntity.ok(masterService.saveDeptLocation(deptLocation));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @DeleteMapping("/dept-locations/{id}")
    public ResponseEntity<?> deleteDeptLocation(@PathVariable Integer id, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        masterService.deleteDeptLocation(id);
        return ResponseEntity.ok().build();
    }

    // Geo Pins / Office Loc Pins
    @GetMapping({"/geo-pins", "/office-loc-pins"})
    public List<TAOfficeLocPins> getGeoPins(
            @RequestParam(required = false) Integer deptNo,
            @RequestParam(required = false) Integer location) {
        return masterService.getOfficeLocPins(deptNo, location);
    }

    @PostMapping({"/geo-pins", "/office-loc-pins"})
    public ResponseEntity<?> saveGeoPin(@RequestBody TAOfficeLocPins pin, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        return ResponseEntity.ok(masterService.saveOfficeLocPin(pin));
    }

    @DeleteMapping({"/geo-pins/{id}", "/office-loc-pins/{id}"})
    public ResponseEntity<?> deleteGeoPin(@PathVariable Integer id, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        masterService.deleteOfficeLocPin(id);
        return ResponseEntity.ok().build();
    }

    // Parameters
    @GetMapping({"/parameters", "/parameters/{recdId}"})
    public List<TAParameter> getParameters(@PathVariable(required = false) String recdId,
                                           @RequestParam(required = false) String type,
                                           @RequestParam(defaultValue = "false") boolean includeInactive,
                                           @AuthenticationPrincipal UserPrincipal user) {
        String filter = (recdId != null && !recdId.trim().isEmpty()) ? recdId : type;
        if (includeInactive && isAdmin(user)) {
            return masterService.getParametersIncludingInactive(filter == null || filter.isBlank() ? null : filter);
        }
        if (filter != null && !filter.trim().isEmpty()) {
            return masterService.getParametersByRecdId(filter);
        }
        return masterService.getAllParameters();
    }

    @GetMapping("/parameters/types")
    public List<TAParameter> getRecordTypes() {
        return masterService.getRecordTypes();
    }

    public record ParameterTypeInput(String code, String name) {}

    @PostMapping("/parameter-types")
    public ResponseEntity<?> createParameterType(@RequestBody ParameterTypeInput input,
                                                 @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        return saveParameterType(input.code(), input.name(), true);
    }

    @PutMapping("/parameter-types/{code}")
    public ResponseEntity<?> updateParameterType(@PathVariable String code, @RequestBody ParameterTypeInput input,
                                                 @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        return saveParameterType(code, input.name(), false);
    }

    private ResponseEntity<?> saveParameterType(String code, String name, boolean create) {
        try {
            return ResponseEntity.ok(masterService.saveParameterType(code, name, create));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        } catch (DataIntegrityViolationException | EntityExistsException | ConstraintViolationException ex) {
            return ResponseEntity.status(409).body(Map.of("message", "The parameter type could not be saved. Refresh and try again."));
        }
    }

    @GetMapping("/shift-groups")
    public List<TAParameter> getShiftGroups() {
        return masterService.getShiftGroups();
    }

    @PostMapping("/parameters")
    public ResponseEntity<?> saveParameter(@RequestBody TAParameter parameter, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        try {
            return ResponseEntity.ok(masterService.saveParameter(parameter));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @DeleteMapping("/parameters/{recdId}/{parmCd}")
    public ResponseEntity<?> deleteParameter(@PathVariable String recdId, @PathVariable String parmCd, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        masterService.deleteParameter(recdId, parmCd);
        return ResponseEntity.ok().build();
    }

    @Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;

    @GetMapping("/employee-master/capabilities")
    public Map<String, Boolean> employeeMasterCapabilities() {
        return Map.of("employeeMasterChanges", !legacyReadOnly);
    }

    private ResponseEntity<Map<String, String>> employeeMasterReadOnlyResponse() {
        return ResponseEntity.status(403).body(Map.of("message", "Employee Master is read-only."));
    }

    // Employees
    @GetMapping("/employees")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<TAEmployee> getEmployees(
            @RequestParam(required = false) Integer deptCode,
            @RequestParam(required = false) Integer locCode,
            @RequestParam(required = false) String empNo,
            @RequestParam(required = false) String jrsrInd) {
        return masterService.getEmployees(deptCode, locCode, empNo, jrsrInd);
    }

    @GetMapping("/employees/{empNo}")
    public ResponseEntity<TAEmployee> getEmployeeByNo(@PathVariable String empNo,
                                                      @AuthenticationPrincipal UserPrincipal user) {
        if (user == null || !user.canAccessEmployee(empNo)) {
            return ResponseEntity.status(403).build();
        }
        return masterService.getEmployeeByEmpNo(empNo)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/employees")
    public ResponseEntity<?> saveEmployee(@RequestBody TAEmployee employee, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        if (legacyReadOnly) return employeeMasterReadOnlyResponse();
        try {
            return ResponseEntity.ok(masterService.saveEmployee(employee));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @DeleteMapping("/employees/{empNo}")
    public ResponseEntity<?> deleteEmployee(@PathVariable String empNo, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        if (legacyReadOnly) return employeeMasterReadOnlyResponse();
        masterService.deleteEmployee(empNo);
        return ResponseEntity.ok().build();
    }

    // Designations
    @GetMapping("/designations")
    public List<java.util.Map<String, String>> getDesignations() {
        return masterService.getDesignations();
    }

    // Nationalities
    @GetMapping("/nationalities")
    public List<java.util.Map<String, String>> getNationalities() {
        return masterService.getNationalities();
    }

    // Shifts
    @GetMapping("/shifts")
    public List<TAShift> getShifts(
            @RequestParam(required = false) Integer deptCode,
            @RequestParam(required = false) Integer location) {
        return masterService.getShifts(deptCode, location);
    }

    @GetMapping("/shifts/{empNo}")
    public ResponseEntity<TAShift> getShiftByEmpNo(@PathVariable String empNo,
                                                   @AuthenticationPrincipal UserPrincipal user) {
        if (user == null || !user.canAccessEmployee(empNo)) {
            return ResponseEntity.status(403).build();
        }
        return masterService.getShiftByEmpNo(empNo)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/shifts")
    public ResponseEntity<?> saveShift(@RequestBody TAShift shift, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        try {
            return ResponseEntity.ok(masterService.saveShift(shift));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @DeleteMapping("/shifts/{shiftId}")
    public ResponseEntity<?> deleteShift(@PathVariable Integer shiftId, @AuthenticationPrincipal UserPrincipal user) {
        if (!isAdmin(user)) return forbiddenResponse();
        masterService.deleteShift(shiftId);
        return ResponseEntity.ok().build();
    }
}
