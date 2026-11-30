package com.tutorflow.backend.service;

import com.tutorflow.backend.dto.AuthResponse;
import com.tutorflow.backend.dto.LoginRequest;
import com.tutorflow.backend.dto.RegisterRequest;
import com.tutorflow.backend.dto.TeacherProfileDTO;
import com.tutorflow.backend.entity.Branch;
import com.tutorflow.backend.entity.BranchStatus;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.exception.BusinessRuleException;
import com.tutorflow.backend.exception.ResourceNotFoundException;
import com.tutorflow.backend.repository.BranchRepository;
import com.tutorflow.backend.repository.TeacherRepository;
import com.tutorflow.backend.security.JwtService;
import com.tutorflow.backend.util.TeacherProfileMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final TeacherRepository teacherRepository;
    private final BranchRepository branchRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (teacherRepository.existsByEmail(request.getEmail())) {
            throw new BusinessRuleException("A teacher with this email already exists.");
        }

        Teacher teacher = Teacher.builder()
                .fullName(request.getFullName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .businessName(request.getBusinessName())
                .teachingCategory(request.getTeachingCategory())
                .timezone(request.getTimezone())
                .locale(request.getLocale())
                .build();

        Teacher savedTeacher = teacherRepository.save(teacher);

        // Auto-provision the initial branch so every workspace can add students immediately.
        Branch defaultBranch = Branch.builder()
                .teacher(savedTeacher)
                .name("Main Branch")
                .branchCode("MAIN")
                .address("Headquarters")
                .status(BranchStatus.ACTIVE)
                .build();
        branchRepository.save(defaultBranch);

        String jwt = jwtService.generateToken(savedTeacher);
        log.info("event=teacher_registered teacherId={}", savedTeacher.getId());

        return AuthResponse.builder()
                .token(jwt)
                .teacherId(savedTeacher.getId())
                .fullName(savedTeacher.getFullName())
                .email(savedTeacher.getEmail())
                .businessName(savedTeacher.getBusinessName())
                .teachingCategory(savedTeacher.getTeachingCategory())
                .timezone(savedTeacher.getTimezone())
                .locale(savedTeacher.getLocale())
                .onboardingCompleted(TeacherProfileMapper.isOnboardingComplete(savedTeacher))
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
            );
        } catch (AuthenticationException ex) {
            log.warn("event=teacher_login_failed");
            throw ex;
        }

        Teacher teacher = teacherRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BusinessRuleException("Invalid email or password."));

        String jwt = jwtService.generateToken(teacher);
        log.info("event=teacher_logged_in teacherId={}", teacher.getId());

        return AuthResponse.builder()
                .token(jwt)
                .teacherId(teacher.getId())
                .fullName(teacher.getFullName())
                .email(teacher.getEmail())
                .businessName(teacher.getBusinessName())
                .teachingCategory(teacher.getTeachingCategory())
                .timezone(teacher.getTimezone())
                .locale(teacher.getLocale())
                .onboardingCompleted(TeacherProfileMapper.isOnboardingComplete(teacher))
                .build();
    }

    @Transactional(readOnly = true)
    public TeacherProfileDTO getProfile(Teacher principal) {
        return TeacherProfileMapper.toProfile(loadTeacher(principal));
    }

    @Transactional
    public void logout(Teacher principal) {
        Teacher teacher = loadTeacher(principal);
        int currentVersion = teacher.getTokenVersion() == null ? 0 : teacher.getTokenVersion();
        teacher.setTokenVersion(currentVersion + 1);
        teacherRepository.save(teacher);
        log.info("event=teacher_logged_out teacherId={}", teacher.getId());
    }

    private Teacher loadTeacher(Teacher principal) {
        if (principal == null || principal.getId() == null) {
            throw new ResourceNotFoundException("Authenticated teacher not found.");
        }
        return teacherRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated teacher not found."));
    }
}
