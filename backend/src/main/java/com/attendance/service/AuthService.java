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

    public void forgotPassword(ForgotPasswordRequest req) {
        if (req.getUserId() == null || req.getUserId().trim().isEmpty()) {
            throw new RuntimeException("User ID / Employee No is required");
        }
        if (req.getEmailOrMobile() == null || req.getEmailOrMobile().trim().isEmpty()) {
            throw new RuntimeException("Registered Email or Mobile number is required for verification");
        }
        if (req.getNewPassword() == null || req.getNewPassword().trim().length() < 6) {
            throw new RuntimeException("New password must be at least 6 characters");
        }

        String uid = req.getUserId().trim();
        TAAppReg appReg = appRegRepository.findByUserId(uid)
                .or(() -> appRegRepository.findByEmpNo(uid))
                .orElseThrow(() -> new RuntimeException("No account found for User ID / Employee #" + uid));

        String inputVerification = req.getEmailOrMobile().trim().toLowerCase();
        String cleanInputDigits = inputVerification.replaceAll("[^0-9]", "");
        boolean verified = false;

        // Check appReg email & mobile
        if (appReg.getEmail() != null && appReg.getEmail().trim().equalsIgnoreCase(inputVerification)) {
            verified = true;
        }
        if (!cleanInputDigits.isEmpty() && appReg.getMobile() != null && String.valueOf(appReg.getMobile()).contains(cleanInputDigits)) {
            verified = true;
        }

        // Also check linked employee record
        if (!verified && appReg.getEmpNo() != null) {
            Optional<TAEmployee> empOpt = employeeRepository.findByEmpNo(appReg.getEmpNo());
            if (empOpt.isPresent()) {
                TAEmployee emp = empOpt.get();
                if (emp.getEmail() != null && emp.getEmail().trim().equalsIgnoreCase(inputVerification)) {
                    verified = true;
                }
                if (!cleanInputDigits.isEmpty() && emp.getMobile() != null && String.valueOf(emp.getMobile()).contains(cleanInputDigits)) {
                    verified = true;
                }
            }
        }

        if (!verified) {
            throw new RuntimeException("Verification failed: The provided email or mobile does not match our records.");
        }

        String encoded = passwordEncoder.encodeWithSalt(req.getNewPassword().trim(), appReg.getUserId());
        appReg.setPassword(encoded);
        appReg.setUpdBy("FORGOT_PASSWORD");
        appReg.setUpdDt(new Date());
        appRegRepository.save(appReg);
    }

    public void register(RegisterRequest req) {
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

        // Check if an account already exists and whether it was only system-provisioned
        Optional<TAAppReg> existingByEmp = appRegRepository.findByEmpNo(empNo);
        Optional<TAAppReg> existingByUid = appRegRepository.findByUserId(chosenUserId);

        if (existingByUid.isPresent() && !"SYSTEM".equalsIgnoreCase(existingByUid.get().getCreBy())) {
            throw new RuntimeException("User ID '" + chosenUserId + "' is already registered. Please sign in or use Forgot Password.");
        }
        if (existingByEmp.isPresent() && !"SYSTEM".equalsIgnoreCase(existingByEmp.get().getCreBy())) {
            throw new RuntimeException("An account already exists for Employee #" + empNo + ". Please sign in or use Forgot Password.");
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
            emp.setCreBy("SELF_REGISTER");
            emp.setCreDate(new Date());
            employeeRepository.save(emp);
        }

        // Create or update TAAppReg
        TAAppReg appReg = existingByEmp.orElseGet(() -> existingByUid.orElse(new TAAppReg()));
        if (appReg.getUserId() != null && !appReg.getUserId().equalsIgnoreCase(chosenUserId)) {
            appRegRepository.delete(appReg);
            appReg = new TAAppReg();
        }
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
        appReg.setCreBy("SELF_REGISTER");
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
        boolean alreadyRegistered = regOpt.isPresent() && !"SYSTEM".equalsIgnoreCase(regOpt.get().getCreBy());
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

    public void changePassword(String userId, ChangePasswordRequest req) {
        if (userId == null || userId.trim().isEmpty()) {
            throw new RuntimeException("User ID / Employee No is required.");
        }
        if (req.getCurrentPassword() == null || req.getCurrentPassword().trim().isEmpty()) {
            throw new RuntimeException("Current password is required");
        }
        if (req.getNewPassword() == null || req.getNewPassword().trim().length() < 6) {
            throw new RuntimeException("New password must be at least 6 characters");
        }
        if (req.getCurrentPassword().trim().equals(req.getNewPassword().trim())) {
            throw new RuntimeException("New password cannot be the same as your current password");
        }

        String uid = userId.trim();
        TAAppReg appReg = appRegRepository.findByUserId(uid)
                .or(() -> appRegRepository.findByEmpNo(uid))
                .orElseThrow(() -> new RuntimeException("User account not found for: " + uid));

        if (!passwordEncoder.matchesWithSalt(req.getCurrentPassword().trim(), appReg.getPassword(), appReg.getUserId())) {
            throw new RuntimeException("Current password does not match");
        }

        String encoded = passwordEncoder.encodeWithSalt(req.getNewPassword().trim(), appReg.getUserId());
        appReg.setPassword(encoded);
        appReg.setUpdBy(appReg.getUserId());
        appReg.setUpdDt(new Date());
        appRegRepository.save(appReg);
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
