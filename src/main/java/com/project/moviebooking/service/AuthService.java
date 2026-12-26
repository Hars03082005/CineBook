package com.project.moviebooking.service;

import com.project.moviebooking.config.JwtUtil;
import com.project.moviebooking.contracts.IAuthenticable;
import com.project.moviebooking.dto.LoginRequest;
import com.project.moviebooking.dto.LoginResponse;
import com.project.moviebooking.dto.RegisterRequest;
import com.project.moviebooking.model.User;
import com.project.moviebooking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * AuthService — ONLY handles authentication
 * ==========================================
 * SOLID: S — Single Responsibility Principle
 *
 * This class has ONE job: authenticate users.
 * - login()    → verify credentials → return JWT
 * - register() → create account → hash password
 *
 * Profile management (getUserById, updateProfile) lives
 * in UserProfileService — that's the SRP split.
 *
 * SOLID: D — depends on UserRepository abstraction
 * GRASP: Low Coupling — knows nothing about tickets/bookings
 * ==========================================
 */
@Service
@RequiredArgsConstructor
public class AuthService implements IAuthenticable {

    private final UserRepository  userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil         jwtUtil;

    /**
     * Register new user account
     * OOP: Encapsulation — password is hashed before storage
     */
    public User register(RegisterRequest request) {
        if (request.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must be at most 72 UTF-8 bytes.");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("Email already registered: " + request.getEmail());
        }

        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setPhone(request.getPhone());
        user.setRole("USER");
        user.setActive(true);

        return userRepository.insert(user);
    }

    /**
     * Login — verify credentials and return JWT token
     */
    @Override
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password."));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Invalid email or password.");
        }
        if (!user.isActive()) {
            throw new RuntimeException("Account is deactivated. Contact admin.");
        }

        String token = jwtUtil.generateToken(user.getEmail(), user.getRole());

        return new LoginResponse(token, user.getId(), user.getName(),
                user.getEmail(), user.getRole(), "Login successful");
    }

    @Override
    public void logout(String token) {
        // Stateless JWT logout marker (no-op by design).
    }

    @Override
    public boolean validateCredentials(String email, String rawPassword) {
        return userRepository.findByEmail(email)
                .map(user -> passwordEncoder.matches(rawPassword, user.getPassword()))
                .orElse(false);
    }
}
