package com.tutorflow.backend.service;

import com.tutorflow.backend.dto.OnboardingStatusDTO;
import com.tutorflow.backend.dto.TeacherProfileDTO;
import com.tutorflow.backend.dto.UpdateOnboardingRequest;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.exception.ResourceNotFoundException;
import com.tutorflow.backend.repository.TeacherRepository;
import com.tutorflow.backend.util.TeacherProfileMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class OnboardingService {

    private final TeacherRepository teacherRepository;

    @Transactional(readOnly = true)
    public OnboardingStatusDTO getStatus(Teacher principal) {
        Teacher teacher = loadTeacher(principal);
        List<String> missing = new ArrayList<>();
        if (isBlank(teacher.getFullName())) missing.add("fullName");
        if (isBlank(teacher.getBusinessName())) missing.add("businessName");
        if (isBlank(teacher.getTeachingCategory())) missing.add("teachingCategory");

        return OnboardingStatusDTO.builder()
                .completed(missing.isEmpty())
                .missingFields(missing)
                .build();
    }

    @Transactional
    public TeacherProfileDTO updateProfile(Teacher principal, UpdateOnboardingRequest request) {
        Teacher teacher = loadTeacher(principal);
        teacher.setFullName(request.getFullName().trim());
        teacher.setBusinessName(request.getBusinessName().trim());
        teacher.setTeachingCategory(request.getTeachingCategory().trim());
        if (request.getTimezone() != null) {
            teacher.setTimezone(request.getTimezone().trim());
        }
        if (request.getLocale() != null) {
            teacher.setLocale(request.getLocale().trim());
        }
        teacherRepository.save(teacher);
        log.info("event=onboarding_updated teacherId={}", teacher.getId());
        return TeacherProfileMapper.toProfile(teacher);
    }

    private Teacher loadTeacher(Teacher principal) {
        if (principal == null || principal.getId() == null) {
            throw new ResourceNotFoundException("Authenticated teacher not found.");
        }
        return teacherRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated teacher not found."));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
