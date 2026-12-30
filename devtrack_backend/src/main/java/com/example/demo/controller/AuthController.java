package com.example.demo.controller;

import com.example.demo.dto.*;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.model.RefreshToken;
import com.example.demo.model.User;
import com.example.demo.repository.UserRepository;
import com.example.demo.security.JwtUtils;
import com.example.demo.security.UserDetailsImpl;
import com.example.demo.service.EmailService;
import com.example.demo.service.RefreshTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int MAX_RESET_ATTEMPTS = 5;
    private static final String GENERIC_FORGOT_MESSAGE = "If an account with that email exists, a password reset code has been sent.";

    @Autowired
    AuthenticationManager authenticationManager;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    JwtUtils jwtUtils;

    @Autowired
    RefreshTokenService refreshTokenService;

    @Autowired
    EmailService emailService;

    @PostMapping("/login")
    public ResponseEntity<?> authenticateUser(
            @Valid @RequestBody LoginRequest loginRequest,
            HttpServletRequest httpRequest) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(loginRequest.getEmail(), loginRequest.getPassword()));

        SecurityContextHolder.getContext().setAuthentication(authentication);
        String jwt = jwtUtils.generateJwtToken(authentication);

        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        String deviceInfo = httpRequest.getHeader("User-Agent");
        RefreshTokenService.IssuedRefreshToken issued = refreshTokenService.createRefreshToken(userDetails.getId(),
                deviceInfo);

        User user = userRepository.findById(userDetails.getId()).orElse(null);
        String avatarUrl = (user != null) ? user.getAvatarUrl() : null;

        return ResponseEntity.ok(new JwtResponse(
                jwt,
                issued.rawToken(),
                userDetails.getId(),
                userDetails.getName(),
                userDetails.getEmail(),
                avatarUrl));
    }

    @PostMapping("/register")
    public ResponseEntity<?> registerUser(@Valid @RequestBody SignupRequest signUpRequest) {
        if (userRepository.existsByEmail(signUpRequest.getEmail())) {
            return ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(new MessageResponse("Error: Email is already in use!"));
        }

        User user = new User(
                signUpRequest.getName().trim(),
                signUpRequest.getEmail().trim().toLowerCase(),
                encoder.encode(signUpRequest.getPassword()));

        userRepository.save(user);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MessageResponse("User registered successfully!"));
    }

    @PostMapping("/refreshtoken")
    public ResponseEntity<?> refreshtoken(
            @Valid @RequestBody TokenRefreshRequest request,
            HttpServletRequest httpRequest) {
        String requestRefreshToken = request.getRefreshToken();

        RefreshToken existing = refreshTokenService.findByRawToken(requestRefreshToken).orElse(null);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new MessageResponse("Invalid or expired refresh token. Please log in again."));
        }

        try {
            String deviceInfo = httpRequest.getHeader("User-Agent");
            RefreshTokenService.IssuedRefreshToken rotated = refreshTokenService.rotateRefreshToken(existing,
                    deviceInfo);
            String newAccessToken = jwtUtils.generateTokenFromEmail(rotated.entity().getUser().getEmail());
            return ResponseEntity.ok(new TokenRefreshResponse(newAccessToken, rotated.rawToken()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new MessageResponse(e.getMessage()));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@Valid @RequestBody(required = false) LogoutRequest request) {
        if (request != null && request.getRefreshToken() != null && !request.getRefreshToken().isBlank()) {
            refreshTokenService.revokeByRawToken(request.getRefreshToken());
        }
        return ResponseEntity.ok(new MessageResponse("Logged out successfully."));
    }

    @PostMapping("/logout-all")
    public ResponseEntity<?> logoutAll(@AuthenticationPrincipal UserDetailsImpl userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("Unauthorized"));
        }
        refreshTokenService.deleteByUserId(userDetails.getId());
        return ResponseEntity.ok(new MessageResponse("Logged out from all devices."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        User user = userRepository.findByEmail(request.getEmail().trim().toLowerCase()).orElse(null);
        if (user == null) {
            return ResponseEntity.ok(new MessageResponse(GENERIC_FORGOT_MESSAGE));
        }

        String resetCode = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        user.setResetPasswordToken(encoder.encode(resetCode));
        user.setResetPasswordExpiry(LocalDateTime.now().plusMinutes(15));
        user.setResetPasswordAttempts(0);
        userRepository.save(user);

        emailService.sendPasswordResetCode(user.getEmail(), resetCode);

        return ResponseEntity.ok(new MessageResponse(GENERIC_FORGOT_MESSAGE));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        User user = userRepository.findByEmail(request.getEmail().trim().toLowerCase()).orElse(null);
        if (user == null || user.getResetPasswordToken() == null || user.getResetPasswordExpiry() == null) {
            return ResponseEntity.badRequest()
                    .body(new MessageResponse("Error: Invalid or expired reset code."));
        }

        if (user.getResetPasswordExpiry().isBefore(LocalDateTime.now())) {
            clearResetState(user);
            userRepository.save(user);
            return ResponseEntity.badRequest()
                    .body(new MessageResponse("Error: Invalid or expired reset code."));
        }

        if (user.getResetPasswordAttempts() >= MAX_RESET_ATTEMPTS) {
            clearResetState(user);
            userRepository.save(user);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(new MessageResponse("Error: Too many failed attempts. Please request a new reset code."));
        }

        if (!encoder.matches(request.getResetCode(), user.getResetPasswordToken())) {
            int attempts = user.getResetPasswordAttempts() + 1;
            user.setResetPasswordAttempts(attempts);
            if (attempts >= MAX_RESET_ATTEMPTS) {
                clearResetState(user);
            }
            userRepository.save(user);
            return ResponseEntity.badRequest()
                    .body(new MessageResponse("Error: Invalid or expired reset code."));
        }

        user.setPassword(encoder.encode(request.getNewPassword()));
        clearResetState(user);
        userRepository.save(user);
        refreshTokenService.deleteByUserId(user.getId());

        return ResponseEntity.ok(new MessageResponse(
                "Password has been reset successfully! Please login with your new password."));
    }

    @GetMapping("/profile")
    public ResponseEntity<?> getProfile(@AuthenticationPrincipal UserDetailsImpl userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("Unauthorized"));
        }

        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        return ResponseEntity.ok(new JwtResponse(
                null,
                null,
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getAvatarUrl()));
    }

    @PutMapping("/profile")
    public ResponseEntity<?> updateProfile(
            @AuthenticationPrincipal UserDetailsImpl userDetails,
            @Valid @RequestBody UpdateProfileRequest request) {
        if (userDetails == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("Unauthorized"));
        }

        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        user.setName(request.getName().trim());
        if (request.getAvatarUrl() != null) {
            user.setAvatarUrl(request.getAvatarUrl().trim());
        }
        userRepository.save(user);

        return ResponseEntity.ok(new JwtResponse(
                null,
                null,
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getAvatarUrl()));
    }

    @PutMapping("/change-password")
    public ResponseEntity<?> changePassword(
            @AuthenticationPrincipal UserDetailsImpl userDetails,
            @Valid @RequestBody ChangePasswordRequest request) {
        if (userDetails == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("Unauthorized"));
        }

        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (!encoder.matches(request.getCurrentPassword(), user.getPassword())) {
            return ResponseEntity.badRequest()
                    .body(new MessageResponse("Error: Current password does not match!"));
        }

        user.setPassword(encoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshTokenService.deleteByUserId(user.getId());

        return ResponseEntity.ok(new MessageResponse("Password updated successfully!"));
    }

    private void clearResetState(User user) {
        user.setResetPasswordToken(null);
        user.setResetPasswordExpiry(null);
        user.setResetPasswordAttempts(0);
    }
}
