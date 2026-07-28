package com.pdf2data.platform.auth.service;

import com.pdf2data.platform.auth.dto.AuthResponse;
import com.pdf2data.platform.auth.dto.LoginRequest;
import com.pdf2data.platform.auth.dto.RegistrationRequest;
import com.pdf2data.platform.auth.entity.User;
import com.pdf2data.platform.auth.repository.UserRepository;
import com.pdf2data.platform.auth.security.JwtUtil;
import com.pdf2data.platform.common.enums.UserRole;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;

    @Autowired
    private CloudinaryService cloudinaryService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtUtil jwtUtil,
                       AuthenticationManager authenticationManager,
                       UserDetailsService userDetailsService, EmailService emailService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.authenticationManager = authenticationManager;
        this.userDetailsService = userDetailsService;
        this.emailService = emailService;

    }

    public String registerUser(RegistrationRequest registrationRequest) {
        if (userRepository.existsByUsername(registrationRequest.getUsername())) {
            throw new RuntimeException("Error: Username is already taken!");
        }

        if (userRepository.existsByEmail(registrationRequest.getEmail())) {
            throw new RuntimeException("Error: Email is already in use!");
        }

        final String MASTER_ADMIN_SECRET = "admin@123";
        UserRole assignedRole = UserRole.ROLE_USER;

        if (registrationRequest.getAdminSecretKey() != null && !registrationRequest.getAdminSecretKey().isEmpty()) {
            if (MASTER_ADMIN_SECRET.equals(registrationRequest.getAdminSecretKey())) {
                assignedRole = UserRole.ROLE_ADMIN;
            } else {
                throw new RuntimeException("Error: Invalid Admin Secret Key! Registration denied.");
            }
        }

        User user = User.builder()
                .username(registrationRequest.getUsername())
                .email(registrationRequest.getEmail())
                .password(passwordEncoder.encode(registrationRequest.getPassword()))
                .role(assignedRole)
                .build();

        userRepository.save(user);
        return "User registered successfully with role: " + assignedRole.name();
    }

    public AuthResponse authenticateUser(LoginRequest loginRequest) {

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(loginRequest.getEmail(), loginRequest.getPassword())
        );

        final UserDetails userDetails = userDetailsService.loadUserByUsername(loginRequest.getEmail());
        final String jwt = jwtUtil.generateToken(userDetails);
        User user = userRepository.findByEmail(loginRequest.getEmail())
                .orElseThrow(() -> new RuntimeException("User context tracking error."));

        return new AuthResponse(jwt, user.getUsername(), user.getRole().name());
    }

    public User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found with email: " + email));
    }

    @Transactional
    public User updateProfile(String currentEmail, String username, String profilePicture) {
        User user = getUserByEmail(currentEmail);

        if (username != null && !username.isBlank()) {
            user.setUsername(username);
        }
        if (profilePicture != null) {
            user.setProfilePicture(profilePicture);
        }

        return userRepository.save(user);
    }

    @Transactional
    public void changeEmail(String currentEmail, String newEmail, String password) {
        User user = getUserByEmail(currentEmail);

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new RuntimeException("Incorrect password confirmation");
        }

        if (userRepository.existsByEmail(newEmail)) {
            throw new RuntimeException("Email address is already in use");
        }

        user.setEmail(newEmail);
        userRepository.save(user);
    }

    @Transactional
    public void changePassword(String currentEmail, String currentPassword, String newPassword) {
        User user = getUserByEmail(currentEmail);

        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new RuntimeException("Incorrect current password");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    @Transactional
    public User updateAvatar(String email, MultipartFile file) throws IOException {
        User user = getUserByEmail(email);

        if (file != null && !file.isEmpty()) {
            String imageUrl = cloudinaryService.uploadImage(file);
            user.setProfilePicture(imageUrl);
        }

        return userRepository.save(user);
    }

    @Transactional
    public void createPasswordResetTokenAndSendEmail(String email) {
        User user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new RuntimeException("User with this email was not found."));

        String token = UUID.randomUUID().toString();
        user.setResetToken(token);
        user.setResetTokenExpiry(LocalDateTime.now().plusMinutes(15));
        userRepository.save(user);
        emailService.sendPasswordResetEmail(user.getEmail(), token);
    }

    @Transactional
    public void resetPasswordWithToken(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new RuntimeException("Invalid reset token.");
        }

        User user = userRepository.findByResetToken(token)
                .orElseThrow(() -> new RuntimeException("Invalid or expired reset token."));

        if (user.getResetTokenExpiry() != null && user.getResetTokenExpiry().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("Reset token has expired. Please request a new one.");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setResetToken(null);
        user.setResetTokenExpiry(null);

        userRepository.save(user);
    }
}