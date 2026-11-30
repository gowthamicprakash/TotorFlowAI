package com.tutorflow.backend.service;

import com.tutorflow.backend.dto.BranchDTO;
import com.tutorflow.backend.entity.Branch;
import com.tutorflow.backend.entity.BranchStatus;
import com.tutorflow.backend.entity.StudentStatus;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.exception.BusinessRuleException;
import com.tutorflow.backend.exception.ResourceNotFoundException;
import com.tutorflow.backend.repository.BranchRepository;
import com.tutorflow.backend.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class BranchService {

    private static final int MAX_CODE_LENGTH = 32;

    private final BranchRepository branchRepository;
    private final StudentRepository studentRepository;

    public List<BranchDTO> getBranchesForTeacher(Teacher teacher) {
        List<Branch> branches = branchRepository
                .findByTeacherIdAndStatusOrderByNameAsc(teacher.getId(), BranchStatus.ACTIVE);
        return mapWithCounts(branches, teacher);
    }

    public List<BranchDTO> getBranches(Teacher teacher, BranchStatus status, String search) {
        String query = trimToNull(search);
        List<Branch> branches;
        if (query != null) {
            branches = status == null
                    ? branchRepository.searchAllStatuses(teacher.getId(), query)
                    : branchRepository.searchByStatus(teacher.getId(), status, query);
            return mapWithCounts(branches, teacher);
        }
        if (status != null) {
            return mapWithCounts(branchRepository
                    .findByTeacherIdAndStatusOrderByNameAsc(teacher.getId(), status), teacher);
        }
        return mapWithCounts(branchRepository.findByTeacherIdOrderByNameAsc(teacher.getId()), teacher);
    }

    public BranchDTO getBranchById(Long branchId, Teacher teacher) {
        Branch branch = getBranchEntity(branchId, teacher);
        long activeStudents = countActiveStudents(branchId, teacher);
        return mapToDTO(branch, activeStudents);
    }

    @Transactional
    public BranchDTO createBranch(BranchDTO dto, Teacher teacher) {
        String code = resolveNewBranchCode(teacher, dto.getBranchCode(), dto.getName());

        Branch branch = Branch.builder()
                .teacher(teacher)
                .name(dto.getName().trim())
                .branchCode(code)
                .address(trimToNull(dto.getAddress()))
                .city(trimToNull(dto.getCity()))
                .state(trimToNull(dto.getState()))
                .postalCode(trimToNull(dto.getPostalCode()))
                .contactNumber(trimToNull(dto.getContactNumber()))
                .email(trimToNull(dto.getEmail()))
                .status(BranchStatus.ACTIVE)
                .build();

        Branch saved = saveBranch(branch, code);
        log.info("event=branch_created branchId={} teacherId={} code={}",
                saved.getId(), teacher.getId(), saved.getBranchCode());
        return mapToDTO(saved, 0);
    }

    @Transactional
    public BranchDTO updateBranch(Long branchId, BranchDTO dto, Teacher teacher) {
        Branch branch = getBranchEntity(branchId, teacher);

        if (dto.getBranchCode() != null && !dto.getBranchCode().isBlank()) {
            String code = normalizeCode(dto.getBranchCode());
            if (code.isBlank()) {
                throw new BusinessRuleException("Branch code must contain letters or numbers.");
            }
            if (!code.equalsIgnoreCase(branch.getBranchCode())
                    && branchRepository.existsByTeacherIdAndBranchCodeIgnoreCaseAndIdNot(
                    teacher.getId(), code, branch.getId())) {
                throw new BusinessRuleException(
                        "Branch code \"" + code + "\" is already used by another branch in your academy.");
            }
            branch.setBranchCode(code);
        }

        branch.setName(dto.getName().trim());
        branch.setAddress(trimToNull(dto.getAddress()));
        branch.setCity(trimToNull(dto.getCity()));
        branch.setState(trimToNull(dto.getState()));
        branch.setPostalCode(trimToNull(dto.getPostalCode()));
        branch.setContactNumber(trimToNull(dto.getContactNumber()));
        branch.setEmail(trimToNull(dto.getEmail()));

        Branch saved = saveBranch(branch, branch.getBranchCode());
        return mapToDTO(saved, countActiveStudents(saved.getId(), teacher));
    }

    @Transactional
    public BranchDTO updateAddress(Long branchId, String address, Teacher teacher) {
        Branch branch = getBranchEntity(branchId, teacher);
        branch.setAddress(trimToNull(address));
        Branch saved = branchRepository.save(branch);
        return mapToDTO(saved, countActiveStudents(saved.getId(), teacher));
    }

    @Transactional
    public BranchDTO archiveBranch(Long branchId, Teacher teacher) {
        Branch branch = getBranchEntity(branchId, teacher);
        if (branch.getStatus() == BranchStatus.ARCHIVED) {
            return mapToDTO(branch, countActiveStudents(branchId, teacher));
        }

        long activeStudents = countActiveStudents(branchId, teacher);
        if (activeStudents > 0) {
            throw new BusinessRuleException("This branch still has " + activeStudents
                    + " active " + (activeStudents == 1 ? "student" : "students")
                    + ". Transfer or withdraw them before archiving the branch.");
        }

        long remainingActive = branchRepository
                .countByTeacherIdAndStatus(teacher.getId(), BranchStatus.ACTIVE);
        if (remainingActive <= 1) {
            throw new BusinessRuleException(
                    "Your academy must keep at least one active branch. Create another branch before archiving this one.");
        }

        branch.setStatus(BranchStatus.ARCHIVED);
        branchRepository.save(branch);
        log.info("event=branch_archived branchId={} teacherId={}", branchId, teacher.getId());
        return mapToDTO(branch, 0);
    }

    @Transactional
    public BranchDTO restoreBranch(Long branchId, Teacher teacher) {
        Branch branch = getBranchEntity(branchId, teacher);
        if (branch.getStatus() == BranchStatus.ACTIVE) {
            return mapToDTO(branch, countActiveStudents(branchId, teacher));
        }

        branch.setStatus(BranchStatus.ACTIVE);
        branchRepository.save(branch);
        log.info("event=branch_restored branchId={} teacherId={}", branchId, teacher.getId());
        return mapToDTO(branch, countActiveStudents(branchId, teacher));
    }

    public Branch getBranchEntity(Long branchId, Teacher teacher) {
        return branchRepository.findByIdAndTeacherId(branchId, teacher.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found with id: " + branchId));
    }

    public Branch getActiveBranchEntity(Long branchId, Teacher teacher) {
        Branch branch = getBranchEntity(branchId, teacher);
        if (branch.getStatus() != BranchStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Branch \"" + branch.getName() + "\" is archived. Choose an active branch.");
        }
        return branch;
    }

    public long countActiveStudents(Long branchId, Teacher teacher) {
        return studentRepository.countByBranchIdAndTeacherIdAndStatus(
                branchId, teacher.getId(), StudentStatus.ACTIVE);
    }

    public BranchStatus parseStatus(String value) {
        String normalized = trimToNull(value);
        if (normalized == null || "ALL".equalsIgnoreCase(normalized)) {
            return null;
        }
        try {
            return BranchStatus.valueOf(normalized.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException("Unknown branch status \"" + value
                    + "\". Use ACTIVE, ARCHIVED or ALL.");
        }
    }

    private List<BranchDTO> mapWithCounts(List<Branch> branches, Teacher teacher) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : studentRepository.countByBranchGrouped(teacher.getId(), StudentStatus.ACTIVE)) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return branches.stream()
                .map(branch -> mapToDTO(branch, counts.getOrDefault(branch.getId(), 0L)))
                .collect(Collectors.toList());
    }

    private String resolveNewBranchCode(Teacher teacher, String requestedCode, String name) {
        if (requestedCode != null && !requestedCode.isBlank()) {
            String code = normalizeCode(requestedCode);
            if (code.isBlank()) {
                throw new BusinessRuleException("Branch code must contain letters or numbers.");
            }
            if (branchRepository.existsByTeacherIdAndBranchCodeIgnoreCase(teacher.getId(), code)) {
                throw new BusinessRuleException(
                        "Branch code \"" + code + "\" is already used by another branch in your academy.");
            }
            return code;
        }

        String base = normalizeCode(name);
        if (base.isBlank()) {
            base = "BRANCH";
        }
        String candidate = base;
        int suffix = 2;
        while (branchRepository.existsByTeacherIdAndBranchCodeIgnoreCase(teacher.getId(), candidate)) {
            String suffixText = "-" + suffix++;
            int keep = Math.min(base.length(), MAX_CODE_LENGTH - suffixText.length());
            candidate = base.substring(0, keep) + suffixText;
        }
        return candidate;
    }

    private String normalizeCode(String value) {
        if (value == null) {
            return "";
        }
        String slug = value.trim().toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return slug.length() > MAX_CODE_LENGTH ? slug.substring(0, MAX_CODE_LENGTH) : slug;
    }

    private Branch saveBranch(Branch branch, String code) {
        try {
            return branchRepository.saveAndFlush(branch);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException(
                    "Branch code \"" + code + "\" is already used by another branch in your academy.");
        }
    }

    private BranchDTO mapToDTO(Branch branch, long activeStudentCount) {
        return BranchDTO.builder()
                .id(branch.getId())
                .name(branch.getName())
                .branchCode(branch.getBranchCode())
                .address(branch.getAddress())
                .city(branch.getCity())
                .state(branch.getState())
                .postalCode(branch.getPostalCode())
                .contactNumber(branch.getContactNumber())
                .email(branch.getEmail())
                .status(branch.getStatus())
                .activeStudentCount(activeStudentCount)
                .build();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
