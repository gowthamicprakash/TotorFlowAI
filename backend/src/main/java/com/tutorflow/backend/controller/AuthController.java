package com.tutorflow.backend.controller;

import com.tutorflow.backend.dto.AuthResponse;
import com.tutorflow.backend.dto.LoginRequest;
import com.tutorflow.backend.dto.RegisterRequest;
import com.tutorflow.backend.dto.TeacherProfileDTO;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    public ResponseEntity<TeacherProfileDTO> me(@AuthenticationPrincipal Teacher teacher) {
        return ResponseEntity.ok(authService.getProfile(teacher));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Teacher teacher) {
        authService.logout(teacher);
        return ResponseEntity.noContent().build();
    }
}
