package com.tutorflow.backend.util;

import com.tutorflow.backend.dto.TeacherProfileDTO;
import com.tutorflow.backend.entity.Teacher;

public final class TeacherProfileMapper {

    private TeacherProfileMapper() {
    }

    public static TeacherProfileDTO toProfile(Teacher teacher) {
        return TeacherProfileDTO.builder()
                .teacherId(teacher.getId())
                .fullName(teacher.getFullName())
                .email(teacher.getEmail())
                .businessName(teacher.getBusinessName())
                .teachingCategory(teacher.getTeachingCategory())
                .timezone(teacher.getTimezone())
                .locale(teacher.getLocale())
                .onboardingCompleted(isOnboardingComplete(teacher))
                .build();
    }

    public static boolean isOnboardingComplete(Teacher teacher) {
        return notBlank(teacher.getBusinessName()) && notBlank(teacher.getTeachingCategory());
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
