package com.attendance.service;

import com.attendance.dto.*;
import com.attendance.entity.TAAppReg;
import com.attendance.entity.TAEmployee;
import com.attendance.repository.TAAppRegRepository;
import com.attendance.repository.TAEmployeeRepository;
import com.attendance.security.JwtTokenProvider;
import com.attendance.security.LegacyPasswordEncoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.Optional;

@Service
public class AuthService {

    @Autowired
    private TAAppRegRepository appRegRepository;

    @Autowired
    private TAEmployeeRepository employeeRepository;

    @Autowired
    private LegacyPasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider tokenProvider;

    public JwtAuthResponse authenticate(LoginRequest loginRequest) {
        String userId = loginRequest.getUserId().trim();
        String password = loginRequest.getPassword().trim();

        TAAppReg appReg = appRegRepository.findByUserId(userId)
                .orElseThrow(() -> new RuntimeException("Invalid username or password"));

        if (!passwordEncoder.matchesWithSalt(password, appReg.getPassword(), userId)) {
            throw new RuntimeException("Invalid username or password");
        }

        if (!"A".equalsIgnoreCase(appReg.getStatus())) {
            throw new RuntimeException("Account is inactive or disabled");
        }

        String displayName = appReg.getName();
        if (displayName == null && appReg.getEmpNo() != null) {
            Optional<TAEmployee> emp = employeeRepository.findByEmpNo(appReg.getEmpNo());
            if (emp.isPresent()) {
                displayName = emp.get().getEmpName();
            }
        }
        if (displayName == null) {
            displayName = "User " + userId;
        }

        String token = tokenProvider.generateToken(
                appReg.getUserId(),
                appReg.getEmpNo(),
                displayName,
                appReg.getUserRole()
        );

        return new JwtAuthResponse(
                token,
                appReg.getUserId(),
                appReg.getEmpNo(),
                displayName,
                appReg.getUserRole()
        );
    }

    public JwtAuthResponse getCurrentSession(String userId) {
        TAAppReg appReg = appRegRepository.findByUserId(userId)
                .orElseThrow(() -> new RuntimeException("Account not found"));
        if (!"A".equalsIgnoreCase(appReg.getStatus())) {
            throw new RuntimeException("Account is inactive or disabled");
        }
        String displayName = appReg.getName();
        if (displayName == null && appReg.getEmpNo() != null) {
            Optional<TAEmployee> emp = employeeRepository.findByEmpNo(appReg.getEmpNo());
            if (emp.isPresent()) {
                displayName = emp.get().getEmpName();
            }
        }
        if (displayName == null) {
            displayName = "User " + userId;
        }
        String token = tokenProvider.generateToken(
                appReg.getUserId(),
                appReg.getEmpNo(),
                displayName,
                appReg.getUserRole()
        );
        return new JwtAuthResponse(
                token,
                appReg.getUserId(),
                appReg.getEmpNo(),
                displayName,
                appReg.getUserRole()
        );
    }

    @Transactional
    public void register(RegisterRequest req, String adminUser) {
        if (req.getEmpNo() == null || req.getEmpNo().trim().isEmpty()) {
            throw new RuntimeException("Employee Number is required");
        }
        if (req.getName() == null || req.getName().trim().isEmpty()) {
            throw new RuntimeException("Full Name is required");
        }
        if (req.getPassword() == null || req.getPassword().trim().length() < 6) {
            throw new RuntimeException("Password must be at least 6 characters");
        }

        String empNo = req.getEmpNo().trim();
        String chosenUserId = (req.getUserId() != null && !req.getUserId().trim().isEmpty()) ? req.getUserId().trim() : empNo;
        String name = req.getName().trim();

        if (empNo.length() > 10 || chosenUserId.length() > 50 || chosenUserId.contains("/")) {
            throw new IllegalArgumentException("Enter an employee number up to 10 characters and a user ID up to 50 characters without slashes.");
        }
        if (appRegRepository.findByUserId(chosenUserId).isPresent()) {
            throw new IllegalArgumentException("That user ID already exists.");
        }
        if (appRegRepository.findByEmpNo(empNo).isPresent()) {
            throw new IllegalArgumentException("An account already exists for this employee. Use Reset Password to update it.");
        }

        // Check or create employee in ta_employee
        Optional<TAEmployee> empOpt = employeeRepository.findByEmpNo(empNo);
        if (empOpt.isPresent()) {
            TAEmployee emp = empOpt.get();
            if (emp.getEmpName() == null || emp.getEmpName().isEmpty()) {
                emp.setEmpName(name);
            }
            if (req.getEmail() != null && !req.getEmail().trim().isEmpty()) {
                emp.setEmail(req.getEmail().trim());
            }
            if (req.getMobile() != null && !req.getMobile().trim().isEmpty()) {
                emp.setMobile(parseInteger(req.getMobile()));
            }
            employeeRepository.save(emp);
        } else {
            TAEmployee emp = new TAEmployee();
            emp.setEmpNo(empNo);
            emp.setEmpName(name);
            emp.setEmail(req.getEmail() != null ? req.getEmail().trim() : null);
            emp.setMobile(parseInteger(req.getMobile()));
            emp.setDeptCode(req.getDeptCode() != null ? req.getDeptCode() : 1);
            emp.setLocCode(req.getLocCode() != null ? req.getLocCode() : 1);
            emp.setStatus("A");
            emp.setCntryCd(1);
            emp.setCompCode(1);
            emp.setCreBy(adminUser);
            emp.setCreDate(new Date());
            employeeRepository.save(emp);
        }

        TAAppReg appReg = new TAAppReg();
        appReg.setUserId(chosenUserId);
        appReg.setEmpNo(empNo);
        appReg.setName(name);
        appReg.setEmail(req.getEmail() != null ? req.getEmail().trim() : null);
        appReg.setMobile(parseInteger(req.getMobile()));
        if (appReg.getUserRole() == null) {
            appReg.setUserRole(1); // Standard Employee role
        }
        appReg.setStatus("A");
        appReg.setCntryCd(1);
        appReg.setCompCd(1);
        appReg.setPassword(passwordEncoder.encodeWithSalt(req.getPassword().trim(), chosenUserId));
        appReg.setCreBy(adminUser);
        appReg.setCreDt(new Date());
        appRegRepository.save(appReg);
    }

    public java.util.Map<String, Object> validateEmployeeForRegistration(String empNo) {
        java.util.Map<String, Object> res = new java.util.LinkedHashMap<>();
        if (empNo == null || empNo.trim().isEmpty()) {
            res.put("found", false);
            return res;
        }
        String key = empNo.trim();
        Optional<TAEmployee> empOpt = employeeRepository.findByEmpNo(key);
        Optional<TAAppReg> regOpt = appRegRepository.findByEmpNo(key);
        boolean alreadyRegistered = regOpt.isPresent();
        res.put("alreadyRegistered", alreadyRegistered);
        if (empOpt.isPresent()) {
            TAEmployee emp = empOpt.get();
            res.put("found", true);
            res.put("empNo", emp.getEmpNo());
            res.put("empName", emp.getEmpName() != null ? emp.getEmpName() : "");
            res.put("email", emp.getEmail() != null ? emp.getEmail() : "");
            res.put("mobile", emp.getMobile() != null ? String.valueOf(emp.getMobile()) : "");
            res.put("deptCode", emp.getDeptCode());
            res.put("locCode", emp.getLocCode());
        } else {
            res.put("found", false);
        }
        return res;
    }

    @Transactional
    public void resetPassword(String userId, String newPassword, String adminUser) {
        if (newPassword == null || newPassword.trim().length() < 6) {
            throw new IllegalArgumentException("New password must be at least 6 characters.");
        }
        TAAppReg account = appRegRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("User account not found."));
        account.setPassword(passwordEncoder.encodeWithSalt(newPassword.trim(), account.getUserId()));
        account.setUpdBy(adminUser);
        account.setUpdDt(new Date());
        appRegRepository.save(account);
    }

    private Integer parseInteger(String s) {
        if (s == null) return null;
        String clean = s.replaceAll("[^0-9]", "");
        if (clean.isEmpty()) return null;
        try {
            if (clean.length() > 9) clean = clean.substring(clean.length() - 9);
            return Integer.parseInt(clean);
        } catch (Exception e) {
            return null;
        }
    }
}
