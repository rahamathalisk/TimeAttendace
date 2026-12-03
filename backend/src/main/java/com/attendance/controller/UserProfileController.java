package com.attendance.controller;

import com.attendance.security.UserPrincipal;
import com.attendance.service.UserProfileService;
import com.attendance.service.UserProfileService.Details;
import com.attendance.service.UserProfileService.Profile;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/auth/profile")
public class UserProfileController {
    private final UserProfileService profiles;

    public UserProfileController(UserProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public ResponseEntity<Profile> get(@AuthenticationPrincipal UserPrincipal user) {
        return result(profiles.get(user.getUserId()));
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Profile> update(@AuthenticationPrincipal UserPrincipal user,
                                          @Valid @RequestPart("details") Details details,
                                          @RequestPart(value = "photo", required = false) MultipartFile photo) {
        return result(profiles.update(user.getUserId(), details, photo));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> invalidDetails() {
        return invalidInput(new IllegalArgumentException("Check your name, email address and mobile number."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidInput(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
    }

    private ResponseEntity<Profile> result(Profile profile) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profile);
    }
}
