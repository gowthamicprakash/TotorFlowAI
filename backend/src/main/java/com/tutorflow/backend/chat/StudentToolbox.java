package com.tutorflow.backend.chat;

import com.tutorflow.backend.ai.StudentCommandParser;
import com.tutorflow.backend.dto.BulkTransferRequest;
import com.tutorflow.backend.dto.BulkTransferResultDTO;
import com.tutorflow.backend.dto.StudentDTO;
import com.tutorflow.backend.dto.TransferStudentRequest;
import com.tutorflow.backend.entity.StudentStatus;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.exception.BusinessRuleException;
import com.tutorflow.backend.service.StudentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * The allowlisted business operations the assistant may invoke.
 * Every operation derives the authenticated teacher from trusted backend code.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StudentToolbox {

    private final StudentService studentService;
    private final StudentCommandParser parser;

    public StudentDTO addStudent(Teacher teacher, Map<String, Object> payload) {
        Long branchId = asLong(payload.get("branchId"));
        if (branchId == null) {
            throw new BusinessRuleException("A branch is required to add a student.");
        }

        String fullName = asString(payload.get("fullName"));
        if (fullName == null) {
            throw new BusinessRuleException("A student name is required.");
        }

        String contactNumber = parser.normalizeContact(asString(payload.get("contactNumber")));
        if (!parser.isValidContact(contactNumber)) {
            throw new BusinessRuleException("A valid contact number is required.");
        }

        StudentDTO dto = StudentDTO.builder()
                .branchId(branchId)
                .batchId(asLong(payload.get("batchId")))
                .fullName(fullName)
                .contactNumber(contactNumber)
                .parentOrGuardianName(asString(payload.get("parentOrGuardianName")))
                .age(asInteger(payload.get("age")))
                .build();

        StudentDTO created = studentService.createStudent(dto, teacher, true);
        log.info("event=ai_tool_executed tool=add_student teacherId={} studentId={}",
                teacher.getId(), created.getId());
        return created;
    }

    public List<StudentDTO> listStudents(Teacher teacher) {
        return studentService.getAllStudents(teacher);
    }

    public List<StudentDTO> listWithdrawnStudents(Teacher teacher) {
        return studentService.getWithdrawnStudents(teacher);
    }

    public List<StudentDTO> listStudentsByBranch(Teacher teacher, Long branchId) {
        return studentService.getStudentsByBranch(branchId, teacher);
    }

    public List<StudentDTO> findStudents(Teacher teacher, String query) {
        return studentService.searchAllStudents(query, teacher);
    }

    public StudentDTO getStudent(Teacher teacher, Long studentId) {
        StudentDTO student = studentService.getStudentById(studentId, teacher);
        log.info("event=ai_tool_executed tool=get_student teacherId={} studentId={}",
                teacher.getId(), studentId);
        return student;
    }

    public long countStudents(Teacher teacher) {
        return studentService.countStudents(teacher);
    }

    public long countStudents(Teacher teacher, StudentStatus status) {
        return status == StudentStatus.ACTIVE
                ? studentService.countStudents(teacher)
                : studentService.countStudentsByStatus(status, teacher);
    }

    public long countStudentsInBranch(Teacher teacher, Long branchId, StudentStatus status) {
        return studentService.countStudentsInBranch(branchId, status, teacher);
    }

    public List<StudentDTO> findDuplicates(Teacher teacher, String fullName, String contactNumber) {
        return studentService.findDuplicates(teacher, fullName, contactNumber);
    }

    public StudentDTO withdrawStudent(Teacher teacher, Long studentId) {
        StudentDTO student = studentService.withdrawStudent(studentId, null, teacher);
        log.info("event=ai_tool_executed tool=withdraw_student teacherId={} studentId={}",
                teacher.getId(), studentId);
        return student;
    }

    public StudentDTO restoreStudent(Teacher teacher, Long studentId, Long branchId) {
        StudentDTO student = studentService.restoreStudent(studentId, branchId, teacher);
        log.info("event=ai_tool_executed tool=restore_student teacherId={} studentId={}",
                teacher.getId(), studentId);
        return student;
    }

    public StudentDTO transferStudent(Teacher teacher, Long studentId, Long destinationBranchId) {
        StudentDTO student = studentService.transferStudent(studentId,
                TransferStudentRequest.builder().destinationBranchId(destinationBranchId).build(), teacher);
        log.info("event=ai_tool_executed tool=transfer_student teacherId={} studentId={} branchId={}",
                teacher.getId(), studentId, destinationBranchId);
        return student;
    }

    public BulkTransferResultDTO transferAllStudents(Teacher teacher, Long fromBranchId, Long toBranchId) {
        BulkTransferResultDTO result = studentService.bulkTransfer(
                BulkTransferRequest.builder().fromBranchId(fromBranchId).toBranchId(toBranchId).build(), teacher);
        log.info("event=ai_tool_executed tool=bulk_transfer teacherId={} from={} to={} count={}",
                teacher.getId(), fromBranchId, toBranchId, result.getTransferredCount());
        return result;
    }

    public StudentDTO updateContactNumber(Teacher teacher, Long studentId, String contactNumber) {
        StudentDTO student = studentService.updateContactNumber(studentId, contactNumber, teacher);
        log.info("event=ai_tool_executed tool=update_student_phone teacherId={} studentId={}",
                teacher.getId(), studentId);
        return student;
    }

    private String asString(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(value.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer asInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.valueOf(value.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
