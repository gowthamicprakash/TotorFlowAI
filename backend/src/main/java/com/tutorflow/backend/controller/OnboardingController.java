package com.tutorflow.backend.controller;

import com.tutorflow.backend.dto.OnboardingStatusDTO;
import com.tutorflow.backend.dto.TeacherProfileDTO;
import com.tutorflow.backend.dto.UpdateOnboardingRequest;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.service.OnboardingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/onboarding")
@RequiredArgsConstructor
public class OnboardingController {

    private final OnboardingService onboardingService;

    @GetMapping("/status")
    public ResponseEntity<OnboardingStatusDTO> status(@AuthenticationPrincipal Teacher teacher) {
        return ResponseEntity.ok(onboardingService.getStatus(teacher));
    }

    @RequestMapping(method = {RequestMethod.POST, RequestMethod.PUT})
    public ResponseEntity<TeacherProfileDTO> update(
            @Valid @RequestBody UpdateOnboardingRequest request,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(onboardingService.updateProfile(teacher, request));
    }
}
