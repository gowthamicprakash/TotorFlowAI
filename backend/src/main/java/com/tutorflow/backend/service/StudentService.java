package com.tutorflow.backend.service;

import com.tutorflow.backend.dto.BulkTransferRequest;
import com.tutorflow.backend.dto.BulkTransferResultDTO;
import com.tutorflow.backend.dto.PagedResponse;
import com.tutorflow.backend.dto.StudentDTO;
import com.tutorflow.backend.dto.StudentTransferDTO;
import com.tutorflow.backend.dto.TransferStudentRequest;
import com.tutorflow.backend.dto.WithdrawStudentRequest;
import com.tutorflow.backend.entity.Batch;
import com.tutorflow.backend.entity.Branch;
import com.tutorflow.backend.entity.BranchStatus;
import com.tutorflow.backend.entity.Student;
import com.tutorflow.backend.entity.StudentBranchHistory;
import com.tutorflow.backend.entity.StudentStatus;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.exception.BusinessRuleException;
import com.tutorflow.backend.exception.ResourceNotFoundException;
import com.tutorflow.backend.repository.StudentBranchHistoryRepository;
import com.tutorflow.backend.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class StudentService {

    private static final int MIN_CONTACT_DIGITS = 7;
    private static final int MAX_CONTACT_DIGITS = 15;

    private final StudentRepository studentRepository;
    private final StudentBranchHistoryRepository historyRepository;
    private final BranchService branchService;
    private final BatchService batchService;

    public List<StudentDTO> getStudentsByBranch(Long branchId, Teacher teacher) {
        return mapAll(studentRepository.findByTeacherIdAndBranchIdAndStatusOrderByFullNameAsc(
                teacher.getId(), branchId, StudentStatus.ACTIVE));
    }

    public List<StudentDTO> getAllStudents(Teacher teacher) {
        return mapAll(studentRepository.findByTeacherIdAndStatusOrderByFullNameAsc(
                teacher.getId(), StudentStatus.ACTIVE));
    }

    public List<StudentDTO> getWithdrawnStudents(Teacher teacher) {
        return mapAll(studentRepository.findByTeacherIdAndStatusOrderByFullNameAsc(
                teacher.getId(), StudentStatus.WITHDRAWN));
    }

    public List<StudentDTO> getStudents(Long branchId, Long batchId, String search, String statusFilter,
                                        Teacher teacher) {
        StudentStatus status = parseStatus(statusFilter);
        String query = trimToNull(search);
        List<Student> students;

        if (query != null) {
            students = searchEntities(teacher, branchId, query, status, 1000);
        } else if (batchId != null) {
            students = studentRepository.findByBatchIdAndTeacherId(batchId, teacher.getId());
        } else if (branchId != null) {
            students = status == null
                    ? studentRepository.findByBranchIdAndTeacherId(branchId, teacher.getId())
                    : studentRepository.findByTeacherIdAndBranchIdAndStatusOrderByFullNameAsc(
                    teacher.getId(), branchId, status);
        } else {
            students = status == null
                    ? studentRepository.findByTeacherIdOrderByFullNameAsc(teacher.getId())
                    : studentRepository.findByTeacherIdAndStatusOrderByFullNameAsc(teacher.getId(), status);
        }

        return students.stream()
                .filter(student -> batchId == null
                        || (student.getBatch() != null && batchId.equals(student.getBatch().getId())))
                .filter(student -> status == null || student.getStatus() == status)
                .sorted((a, b) -> a.getFullName().compareToIgnoreCase(b.getFullName()))
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public PagedResponse<StudentDTO> searchPaged(Long branchId, String search, String statusFilter,
                                                 int page, int size, Teacher teacher) {
        StudentStatus status = parseStatus(statusFilter);
        String query = trimToNull(search);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "fullName"));
        Long idQuery = parseLong(query);

        Page<Student> result = status == null
                ? studentRepository.searchAllStatuses(teacher.getId(), branchId, query, idQuery, pageable)
                : studentRepository.search(teacher.getId(), status, branchId, query, idQuery, pageable);
        return PagedResponse.of(result, this::mapToDTO);
    }

    public List<StudentDTO> searchStudents(String query, Teacher teacher) {
        return mapAll(studentRepository.findByTeacherIdAndStatusAndFullNameContainingIgnoreCaseOrderByFullNameAsc(
                teacher.getId(), StudentStatus.ACTIVE, query));
    }

    public List<StudentDTO> searchAllStudents(String query, Teacher teacher) {
        return mapAll(studentRepository.findByTeacherIdAndFullNameContainingIgnoreCaseOrderByFullNameAsc(
                teacher.getId(), query));
    }

    public long countStudents(Teacher teacher) {
        return studentRepository.countByTeacherIdAndStatus(teacher.getId(), StudentStatus.ACTIVE);
    }

    public long countStudentsByStatus(StudentStatus status, Teacher teacher) {
        return studentRepository.countByTeacherIdAndStatus(teacher.getId(), status);
    }

    public long countStudentsInBranch(Long branchId, StudentStatus status, Teacher teacher) {
        return studentRepository.countByBranchIdAndTeacherIdAndStatus(branchId, teacher.getId(), status);
    }

    public List<StudentDTO> findDuplicates(Teacher teacher, String fullName, String contactNumber) {
        if (fullName == null || contactNumber == null) {
            return List.of();
        }
        String digits = digits(contactNumber);
        return studentRepository.findByTeacherIdAndFullNameIgnoreCase(teacher.getId(), fullName.trim())
                .stream()
                .filter(student -> student.getContactNumber() != null
                        && digits(student.getContactNumber()).equals(digits))
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public List<StudentDTO> getStudentsByBatch(Long batchId, Teacher teacher) {
        return studentRepository.findByBatchIdAndTeacherId(batchId, teacher.getId())
                .stream()
                .filter(student -> student.getStatus() == StudentStatus.ACTIVE)
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public StudentDTO getStudentById(Long studentId, Teacher teacher) {
        return mapToDTO(getStudentEntity(studentId, teacher));
    }

    public List<StudentDTO> searchStudentsByName(Long branchId, String query, Teacher teacher) {
        return mapAll(studentRepository
                .findByTeacherIdAndStatusAndBranchIdAndFullNameContainingIgnoreCaseOrderByFullNameAsc(
                        teacher.getId(), StudentStatus.ACTIVE, branchId, query));
    }

    @Transactional
    public StudentDTO createStudent(StudentDTO dto, Teacher teacher) {
        return createStudent(dto, teacher, false);
    }

    @Transactional
    public StudentDTO createStudent(StudentDTO dto, Teacher teacher, boolean allowDuplicate) {
        Branch branch = branchService.getActiveBranchEntity(dto.getBranchId(), teacher);
        String fullName = requireText(dto.getFullName(), "Student name is mandatory.");
        String contact = requireValidContact(dto.getContactNumber());

        if (!allowDuplicate) {
            ensureNotDuplicate(teacher, fullName, contact, null);
        }

        Student student = Student.builder()
                .teacher(teacher)
                .branch(branch)
                .batch(resolveBatch(dto.getBatchId(), branch, teacher))
                .fullName(fullName)
                .contactNumber(contact)
                .parentOrGuardianName(trimToNull(dto.getParentOrGuardianName()))
                .email(trimToNull(dto.getEmail()))
                .gender(trimToNull(dto.getGender()))
                .address(trimToNull(dto.getAddress()))
                .age(dto.getAge())
                .dateOfBirth(dto.getDateOfBirth())
                .joiningDate(dto.getJoiningDate() != null ? dto.getJoiningDate() : java.time.LocalDate.now())
                .status(StudentStatus.ACTIVE)
                .active(true)
                .build();

        Student saved = studentRepository.save(student);
        log.info("event=student_created studentId={} teacherId={} branchId={}",
                saved.getId(), teacher.getId(), branch.getId());
        return mapToDTO(saved);
    }

    @Transactional
    public StudentDTO updateStudent(Long studentId, StudentDTO dto, Teacher teacher) {
        Student student = getStudentEntity(studentId, teacher);
        String fullName = requireText(dto.getFullName(), "Student name is mandatory.");
        String contact = requireValidContact(dto.getContactNumber());
        boolean identityChanged = !student.getFullName().equalsIgnoreCase(fullName)
                || !digits(student.getContactNumber()).equals(digits(contact));
        if (identityChanged) {
            ensureNotDuplicate(teacher, fullName, contact, student.getId());
        }

        if (dto.getBranchId() != null && !dto.getBranchId().equals(student.getBranch().getId())) {
            Branch target = branchService.getActiveBranchEntity(dto.getBranchId(), teacher);
            transferTo(student, student.getBranch(), target, null);
        }

        if (dto.getBatchId() != null) {
            student.setBatch(resolveBatch(dto.getBatchId(), student.getBranch(), teacher));
        } else if (dto.getBatchName() == null) {
            student.setBatch(null);
        }

        student.setFullName(fullName);
        student.setContactNumber(contact);
        student.setParentOrGuardianName(trimToNull(dto.getParentOrGuardianName()));
        student.setEmail(trimToNull(dto.getEmail()));
        student.setGender(trimToNull(dto.getGender()));
        student.setAddress(trimToNull(dto.getAddress()));
        student.setAge(dto.getAge());
        student.setDateOfBirth(dto.getDateOfBirth());
        if (dto.getJoiningDate() != null) {
            student.setJoiningDate(dto.getJoiningDate());
        }

        StudentStatus desired = dto.getStatus();
        if (desired == null && dto.getActive() != null) {
            desired = Boolean.TRUE.equals(dto.getActive()) ? StudentStatus.ACTIVE : StudentStatus.WITHDRAWN;
        }
        if (desired != null && desired != student.getStatus()) {
            applyStatus(student, desired, dto.getWithdrawalReason());
        }

        return mapToDTO(studentRepository.save(student));
    }

    @Transactional
    public StudentDTO assignBatch(Long studentId, Long batchId, Teacher teacher) {
        Student student = getStudentEntity(studentId, teacher);
        student.setBatch(resolveBatch(batchId, student.getBranch(), teacher));
        return mapToDTO(studentRepository.save(student));
    }

    @Transactional
    public StudentDTO updateContactNumber(Long studentId, String contactNumber, Teacher teacher) {
        Student student = getStudentEntity(studentId, teacher);
        String contact = requireValidContact(contactNumber);
        if (!digits(student.getContactNumber()).equals(digits(contact))) {
            ensureNotDuplicate(teacher, student.getFullName(), contact, student.getId());
            student.setContactNumber(contact);
        }
        return mapToDTO(studentRepository.save(student));
    }

    @Transactional
    public StudentDTO withdrawStudent(Long studentId, WithdrawStudentRequest request, Teacher teacher) {
        Student student = getStudentEntity(studentId, teacher);
        if (student.getStatus() == StudentStatus.WITHDRAWN) {
            return mapToDTO(student);
        }

        student.setStatus(StudentStatus.WITHDRAWN);
        student.setActive(false);
        student.setWithdrawnAt(request != null && request.getWithdrawalDate() != null
                ? request.getWithdrawalDate().atStartOfDay()
                : LocalDateTime.now());
        student.setWithdrawalReason(request == null ? null : trimToNull(request.getReason()));

        Student saved = studentRepository.save(student);
        log.info("event=student_withdrawn studentId={} teacherId={}", saved.getId(), teacher.getId());
        return mapToDTO(saved);
    }

    @Transactional
    public StudentDTO restoreStudent(Long studentId, Long targetBranchId, Teacher teacher) {
        Student student = getStudentEntity(studentId, teacher);
        if (student.getStatus() == StudentStatus.ACTIVE) {
            return mapToDTO(student);
        }

        Branch current = student.getBranch();
        Branch target;
        if (targetBranchId != null) {
            target = branchService.getActiveBranchEntity(targetBranchId, teacher);
        } else {
            if (current.getStatus() != BranchStatus.ACTIVE) {
                throw new BusinessRuleException("The student's original branch is archived. "
                        + "Choose an active branch to restore the student.");
            }
            target = current;
        }

        if (!target.getId().equals(current.getId())) {
            recordHistory(student, current, target, "Restored to a different branch");
            student.setBranch(target);
            student.setBatch(null);
        }

        student.setStatus(StudentStatus.ACTIVE);
        student.setActive(true);
        student.setWithdrawnAt(null);
        student.setWithdrawalReason(null);

        Student saved = studentRepository.save(student);
        log.info("event=student_restored studentId={} teacherId={} branchId={}",
                saved.getId(), teacher.getId(), target.getId());
        return mapToDTO(saved);
    }

    @Transactional
    public StudentDTO transferStudent(Long studentId, TransferStudentRequest request, Teacher teacher) {
        Student student = getStudentEntity(studentId, teacher);
        if (student.getStatus() != StudentStatus.ACTIVE) {
            throw new BusinessRuleException("Only active students can be transferred. "
                    + "Restore this student first.");
        }

        Branch target = branchService.getActiveBranchEntity(request.getDestinationBranchId(), teacher);
        Branch previous = student.getBranch();
        transferTo(student, previous, target, request.getReason());

        Student saved = studentRepository.save(student);
        log.info("event=student_transferred studentId={} teacherId={} fromBranchId={} toBranchId={}",
                saved.getId(), teacher.getId(), previous.getId(), target.getId());
        return mapToDTO(saved);
    }

    @Transactional
    public BulkTransferResultDTO bulkTransfer(BulkTransferRequest request, Teacher teacher) {
        Branch from = branchService.getBranchEntity(request.getFromBranchId(), teacher);
        Branch to = branchService.getActiveBranchEntity(request.getToBranchId(), teacher);
        if (from.getId().equals(to.getId())) {
            throw new BusinessRuleException("Source and destination branches must be different.");
        }

        List<Student> eligible = studentRepository.findByTeacherIdAndBranchIdAndStatusOrderByFullNameAsc(
                teacher.getId(), from.getId(), StudentStatus.ACTIVE);
        long skipped = studentRepository.countByBranchIdAndTeacherIdAndStatus(
                from.getId(), teacher.getId(), StudentStatus.WITHDRAWN);

        for (Student student : eligible) {
            recordHistory(student, from, to, request.getReason());
            student.setBranch(to);
            student.setBatch(null);
        }
        studentRepository.saveAll(eligible);

        log.info("event=students_bulk_transferred teacherId={} fromBranchId={} toBranchId={} count={}",
                teacher.getId(), from.getId(), to.getId(), eligible.size());

        return BulkTransferResultDTO.builder()
                .fromBranchId(from.getId())
                .fromBranchName(from.getName())
                .toBranchId(to.getId())
                .toBranchName(to.getName())
                .transferredCount(eligible.size())
                .skippedCount((int) skipped)
                .transferredStudents(eligible.stream().map(this::mapToDTO).toList())
                .build();
    }

    public List<StudentTransferDTO> getTransferHistory(Long studentId, Teacher teacher) {
        Student student = getStudentEntity(studentId, teacher);
        return historyRepository
                .findByStudentIdAndTeacherIdOrderByTransferDateDescIdDesc(student.getId(), teacher.getId())
                .stream()
                .map(history -> StudentTransferDTO.builder()
                        .id(history.getId())
                        .studentId(history.getStudent().getId())
                        .studentName(history.getStudent().getFullName())
                        .previousBranchId(history.getPreviousBranch() == null
                                ? null : history.getPreviousBranch().getId())
                        .previousBranchName(history.getPreviousBranch() == null
                                ? null : history.getPreviousBranch().getName())
                        .newBranchId(history.getNewBranch().getId())
                        .newBranchName(history.getNewBranch().getName())
                        .transferDate(history.getTransferDate())
                        .reason(history.getReason())
                        .performedBy(history.getPerformedBy())
                        .build())
                .collect(Collectors.toList());
    }

    public Student getStudentEntity(Long studentId, Teacher teacher) {
        return studentRepository.findByIdAndTeacherId(studentId, teacher.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));
    }

    public StudentStatus parseStatus(String value) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            return StudentStatus.ACTIVE;
        }
        if ("ALL".equalsIgnoreCase(normalized)) {
            return null;
        }
        try {
            return StudentStatus.valueOf(normalized.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException("Unknown student status \"" + value
                    + "\". Use ACTIVE, WITHDRAWN or ALL.");
        }
    }

    private List<Student> searchEntities(Teacher teacher, Long branchId, String query,
                                         StudentStatus status, int limit) {
        Pageable pageable = PageRequest.of(0, Math.max(1, limit), Sort.by(Sort.Direction.ASC, "fullName"));
        Long idQuery = parseLong(query);
        Page<Student> page = status == null
                ? studentRepository.searchAllStatuses(teacher.getId(), branchId, query, idQuery, pageable)
                : studentRepository.search(teacher.getId(), status, branchId, query, idQuery, pageable);
        return page.getContent();
    }

    private Batch resolveBatch(Long batchId, Branch branch, Teacher teacher) {
        if (batchId == null) {
            return null;
        }
        Batch batch = batchService.getBatchEntity(batchId, teacher);
        if (!batch.getBranch().getId().equals(branch.getId())) {
            throw new BusinessRuleException(
                    "Batch \"" + batch.getName() + "\" belongs to a different branch.");
        }
        return batch;
    }

    private void transferTo(Student student, Branch previous, Branch target, String reason) {
        if (target.getId().equals(previous.getId())) {
            return;
        }
        if (target.getStatus() != BranchStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Branch \"" + target.getName() + "\" is archived and cannot receive students.");
        }
        recordHistory(student, previous, target, reason);
        student.setBranch(target);
        student.setBatch(null);
    }

    private void recordHistory(Student student, Branch previous, Branch target, String reason) {
        historyRepository.save(StudentBranchHistory.builder()
                .teacher(student.getTeacher())
                .student(student)
                .previousBranch(previous)
                .newBranch(target)
                .transferDate(LocalDateTime.now())
                .reason(trimToNull(reason))
                .performedBy(student.getTeacher().getFullName())
                .build());
    }

    private void applyStatus(Student student, StudentStatus status, String reason) {
        student.setStatus(status);
        student.setActive(status == StudentStatus.ACTIVE);
        if (status == StudentStatus.WITHDRAWN) {
            if (student.getWithdrawnAt() == null) {
                student.setWithdrawnAt(LocalDateTime.now());
            }
            student.setWithdrawalReason(trimToNull(reason));
        } else {
            if (student.getBranch().getStatus() != BranchStatus.ACTIVE) {
                throw new BusinessRuleException("The student's branch is archived. "
                        + "Choose an active branch before restoring the student.");
            }
            student.setWithdrawnAt(null);
            student.setWithdrawalReason(null);
        }
    }

    private void ensureNotDuplicate(Teacher teacher, String fullName, String contact, Long excludeStudentId) {
        String digits = digits(contact);
        boolean duplicate = studentRepository
                .findByTeacherIdAndFullNameIgnoreCase(teacher.getId(), fullName)
                .stream()
                .filter(student -> excludeStudentId == null || !Objects.equals(student.getId(), excludeStudentId))
                .anyMatch(student -> student.getContactNumber() != null
                        && digits(student.getContactNumber()).equals(digits));
        if (duplicate) {
            throw new BusinessRuleException("A student named \"" + fullName + "\" with contact number "
                    + contact + " already exists in your academy. Update the existing record instead.");
        }
    }

    private String requireText(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new BusinessRuleException(message);
        }
        return trimmed;
    }

    private String requireValidContact(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new BusinessRuleException("Contact number is mandatory.");
        }
        int count = digits(trimmed).length();
        if (count < MIN_CONTACT_DIGITS || count > MAX_CONTACT_DIGITS) {
            throw new BusinessRuleException(
                    "Contact number must contain between " + MIN_CONTACT_DIGITS + " and "
                            + MAX_CONTACT_DIGITS + " digits.");
        }
        return trimmed;
    }

    private String digits(String value) {
        return value == null ? "" : value.replaceAll("[^0-9]", "");
    }

    private Long parseLong(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private List<StudentDTO> mapAll(List<Student> students) {
        return students.stream().map(this::mapToDTO).collect(Collectors.toList());
    }

    private StudentDTO mapToDTO(Student student) {
        return StudentDTO.builder()
                .id(student.getId())
                .branchId(student.getBranch().getId())
                .branchName(student.getBranch().getName())
                .batchId(student.getBatch() != null ? student.getBatch().getId() : null)
                .batchName(student.getBatch() != null ? student.getBatch().getName() : null)
                .fullName(student.getFullName())
                .contactNumber(student.getContactNumber())
                .parentOrGuardianName(student.getParentOrGuardianName())
                .email(student.getEmail())
                .gender(student.getGender())
                .address(student.getAddress())
                .age(student.getAge())
                .dateOfBirth(student.getDateOfBirth())
                .joiningDate(student.getJoiningDate())
                .status(student.getStatus())
                .withdrawnAt(student.getWithdrawnAt())
                .withdrawalReason(student.getWithdrawalReason())
                .active(student.getActive())
                .build();
    }
}
