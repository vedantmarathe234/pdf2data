package com.pdf2data.platform.auth.controller;

import com.pdf2data.platform.auth.dto.AuthResponse;
import com.pdf2data.platform.auth.dto.LoginRequest;
import com.pdf2data.platform.auth.dto.RegistrationRequest;
import com.pdf2data.platform.auth.entity.User;
import com.pdf2data.platform.auth.service.AuthService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<String> registerUser(@RequestBody RegistrationRequest registrationRequest) {
        System.out.println("========== REGISTER API HIT ==========");
        String responseMessage = authService.registerUser(registrationRequest);
        return ResponseEntity.ok(responseMessage);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> authenticateUser(@RequestBody LoginRequest loginRequest) {
        AuthResponse authResponse = authService.authenticateUser(loginRequest);
        return ResponseEntity.ok(authResponse);
    }

    @GetMapping("/me")
    public ResponseEntity<User> getCurrentUser(@AuthenticationPrincipal UserDetails userDetails) {
        User user = authService.getUserByEmail(userDetails.getUsername());
        return ResponseEntity.ok(user);
    }

    @PutMapping("/profile")
    public ResponseEntity<User> updateProfile(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody Map<String, String> request) {

        String username = request.get("username");
        String profilePicture = request.get("profilePicture");

        User updatedUser = authService.updateProfile(userDetails.getUsername(), username, profilePicture);
        return ResponseEntity.ok(updatedUser);
    }


    @PutMapping("/change-email")
    public ResponseEntity<Map<String, String>> changeEmail(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody Map<String, String> request) {

        String newEmail = request.get("newEmail");
        String password = request.get("password");

        authService.changeEmail(userDetails.getUsername(), newEmail, password);
        return ResponseEntity.ok(Map.of("message", "Email updated successfully"));
    }

    @PutMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody Map<String, String> request) {

        String currentPassword = request.get("currentPassword");
        String newPassword = request.get("newPassword");

        authService.changePassword(userDetails.getUsername(), currentPassword, newPassword);
        return ResponseEntity.ok(Map.of("message", "Password changed successfully"));
    }

    @PostMapping(value = "/profile/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadAvatar(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam("file") MultipartFile file) {
        try {
            User updatedUser = authService.updateAvatar(userDetails.getUsername(), file);
            return ResponseEntity.ok(updatedUser);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Avatar upload failed: " + e.getMessage());
        }
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> requestPasswordReset(@RequestBody Map<String, String> request) {
        String email = request.get("email");
        authService.createPasswordResetTokenAndSendEmail(email);

        return ResponseEntity.ok(Map.of("message", "Password reset link sent successfully"));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody Map<String, String> request) {
        String token = request.get("token");
        String newPassword = request.get("newPassword");

        authService.resetPasswordWithToken(token, newPassword);
        return ResponseEntity.ok(Map.of("message", "Password has been successfully updated."));
    }
}