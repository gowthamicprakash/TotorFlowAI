package com.tutorflow.backend.chat;

import com.tutorflow.backend.ai.StudentCommandParser;
import com.tutorflow.backend.dto.StudentDTO;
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

        StudentDTO created = studentService.createStudent(dto, teacher);
        log.info("event=ai_tool_executed tool=add_student teacherId={} studentId={}",
                teacher.getId(), created.getId());
        return created;
    }

    public List<StudentDTO> listStudents(Teacher teacher) {
        return studentService.getAllStudents(teacher);
    }

    public List<StudentDTO> findStudents(Teacher teacher, String query) {
        return studentService.searchStudents(query, teacher);
    }

    public long countStudents(Teacher teacher) {
        return studentService.countStudents(teacher);
    }

    public List<StudentDTO> findDuplicates(Teacher teacher, String fullName, String contactNumber) {
        return studentService.findDuplicates(teacher, fullName, contactNumber);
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
