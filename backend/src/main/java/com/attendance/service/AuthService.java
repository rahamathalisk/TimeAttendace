package com.attendance.service;

import com.attendance.dto.*;
import com.attendance.entity.TAAppReg;
import com.attendance.entity.TAEmployee;
import com.attendance.repository.TAAppRegRepository;
import com.attendance.repository.TAEmployeeRepository;
import com.attendance.security.JwtTokenProvider;
import com.attendance.security.PasswordHasher;
import com.attendance.security.PasswordPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Date;
import java.util.Optional;

@Service
public class AuthService {

    @Autowired
    private ManualAudit audit;

    @Autowired
    private TAAppRegRepository appRegRepository;

    @Autowired
    private TAEmployeeRepository employeeRepository;

    @Autowired
    private PasswordHasher passwordEncoder;

    @Autowired
    private JwtTokenProvider tokenProvider;

    @Autowired
    private AuthSessionStore sessions;

    @Value("${app.legacy-read-only:false}")
    private boolean legacyReadOnly;

    @Transactional
    public JwtAuthResponse authenticate(LoginRequest request) {
        if (request.getUserId() == null || request.getPassword() == null) {
            throw new IllegalArgumentException("User ID and password are required.");
        }
        String userId = request.getUserId().trim();
        Optional<TAAppReg> lookup = legacyReadOnly ? appRegRepository.findByUserId(userId) : appRegRepository.lockByUserId(userId);
        TAAppReg account = lookup.orElseThrow(() -> new IllegalArgumentException("Invalid username or password"));
        if (!passwordEncoder.matches(request.getPassword().trim(), account.getPassword(), account.getUserId())) {
            throw new IllegalArgumentException("Invalid username or password");
        }
        if (!legacyReadOnly && passwordEncoder.needsUpgrade(account.getPassword()) && "A".equalsIgnoreCase(account.getStatus())) {
            // Replace the legacy SHA-256 hash now that the plaintext is known to be correct.
            account.setPassword(passwordEncoder.hash(request.getPassword().trim()));
            appRegRepository.save(account);
        }
        JwtAuthResponse profile = profile(account);
        var issued = tokenProvider.generateToken(profile.getUserId(), profile.getEmpNo(), profile.getName(), profile.getRole());
        profile.setIdleExpiresAtMs(sessions.create(issued.sessionId(), profile.getUserId(), issued.expiresAtMs()));
        profile.setAccessToken(issued.value());
        profile.setSessionId(issued.sessionId());
        profile.setExpiresAtMs(issued.expiresAtMs());
        return profile;
    }

    public JwtAuthResponse getCurrentSession(String userId) {
        return profile(appRegRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found")));
    }

    public void logout(String userId, String sessionId) {
        sessions.revoke(sessionId, userId);
    }

    private JwtAuthResponse profile(TAAppReg account) {
        if (!"A".equalsIgnoreCase(account.getStatus())) {
            throw new IllegalArgumentException("Account is inactive or disabled");
        }
        String name = account.getName();
        if ((name == null || name.isBlank()) && account.getEmpNo() != null) {
            name = employeeRepository.findByEmpNo(account.getEmpNo()).map(TAEmployee::getEmpName).orElse(null);
        }
        if (name == null || name.isBlank()) name = "User " + account.getUserId();
        return new JwtAuthResponse(null, account.getUserId(), account.getEmpNo(), name, account.getUserRole());
    }

    @Transactional
    public void register(RegisterRequest req, String adminUser) {
        if (req.getEmpNo() == null || req.getEmpNo().trim().isEmpty()) {
            throw new RuntimeException("Employee Number is required");
        }
        if (req.getName() == null || req.getName().trim().isEmpty()) {
            throw new RuntimeException("Full Name is required");
        }
        if (!PasswordPolicy.isValid(req.getPassword())) {
            throw new IllegalArgumentException(PasswordPolicy.MESSAGE);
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
        var previousEmployee = audit.before(ManualAudit.RecordType.EMPLOYEE, empNo);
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
        audit.saved(ManualAudit.RecordType.EMPLOYEE, previousEmployee, empNo);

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
        appReg.setPassword(passwordEncoder.hash(req.getPassword().trim()));
        appReg.setCreBy(adminUser);
        appReg.setCreDt(new Date());
        appRegRepository.save(appReg);
        audit.record("USER_ACCOUNT", chosenUserId, "CREATE", null,
                java.util.Map.of("employeeNumber", empNo, "role", appReg.getUserRole()), null);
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
        String nextPassword = validNewPassword(newPassword);
        TAAppReg account = appRegRepository.lockByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("User account not found."));
        savePassword(account, nextPassword, adminUser);
        audit.record("USER_ACCOUNT", account.getUserId(), "PASSWORD_RESET", null, null, null);
    }

    @Transactional
    public void changeOwnPassword(String userId, String sessionId, String currentPassword, String newPassword) {
        String nextPassword = validNewPassword(newPassword);
        TAAppReg account = appRegRepository.lockByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (!"A".equalsIgnoreCase(account.getStatus()) || !sessions.isActive(sessionId, account.getUserId())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (currentPassword == null || !passwordEncoder.matches(currentPassword.trim(),
                account.getPassword(), account.getUserId())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        if (currentPassword.trim().equals(nextPassword)) {
            throw new IllegalArgumentException("Choose a different new password.");
        }
        savePassword(account, nextPassword, account.getUserId());
        audit.record("USER_ACCOUNT", account.getUserId(), "PASSWORD_CHANGE", null, null, null);
    }

    private String validNewPassword(String password) {
        if (!PasswordPolicy.isValid(password)) {
            throw new IllegalArgumentException(PasswordPolicy.MESSAGE);
        }
        return password.trim();
    }

    record PasswordDestination(String userId, String email, String version) {}

    Optional<PasswordDestination> passwordDestination(String identifier) {
        return appRegRepository.findByUserId(identifier)
                .or(() -> appRegRepository.findByEmpNo(identifier))
                .flatMap(this::passwordDestination);
    }

    private Optional<PasswordDestination> passwordDestination(TAAppReg account) {
        if (!"A".equalsIgnoreCase(account.getStatus()) || account.getEmpNo() == null) return Optional.empty();
        return employeeRepository.findByEmpNo(account.getEmpNo()).map(TAEmployee::getEmail)
                .map(String::trim).filter(email -> !email.isEmpty())
                .map(email -> new PasswordDestination(account.getUserId(), email, account.getPassword()));
    }

    @Transactional
    public void changePasswordWithEmail(PasswordDestination expected, boolean change, String currentPassword,
                                        String newPassword) {
        TAAppReg account = appRegRepository.lockByUserId(expected.userId())
                .orElseThrow(() -> new IllegalArgumentException(PasswordOtpService.INVALID_CODE));
        if (passwordDestination(account).filter(expected::equals).isEmpty()) {
            throw new IllegalArgumentException(PasswordOtpService.INVALID_CODE);
        }
        if (change && (currentPassword == null || currentPassword.length() > 256
                || !passwordEncoder.matches(currentPassword.trim(), account.getPassword(), account.getUserId()))) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        String nextPassword = validNewPassword(newPassword);
        if (passwordEncoder.matches(nextPassword, account.getPassword(), account.getUserId())) {
            throw new IllegalArgumentException("Choose a different new password.");
        }
        savePassword(account, nextPassword, account.getUserId());
        audit.recordAs(account.getUserId(), "USER_ACCOUNT", account.getUserId(),
                change ? "PASSWORD_CHANGE" : "PASSWORD_RESET", null, null, "Email verification");
    }

    private void savePassword(TAAppReg account, String password, String updatedBy) {
        account.setPassword(passwordEncoder.hash(password));
        account.setUpdBy(updatedBy.substring(0, Math.min(updatedBy.length(), 30)));
        account.setUpdDt(new Date());
        appRegRepository.save(account);
        sessions.revokeAll(account.getUserId());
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
