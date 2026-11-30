package com.tutorflow.backend.controller;

import com.tutorflow.backend.dto.BulkTransferRequest;
import com.tutorflow.backend.dto.BulkTransferResultDTO;
import com.tutorflow.backend.dto.PagedResponse;
import com.tutorflow.backend.dto.RestoreStudentRequest;
import com.tutorflow.backend.dto.StudentDTO;
import com.tutorflow.backend.dto.StudentTransferDTO;
import com.tutorflow.backend.dto.TransferStudentRequest;
import com.tutorflow.backend.dto.WithdrawStudentRequest;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.service.StudentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/students")
@RequiredArgsConstructor
public class StudentController {

    private final StudentService studentService;

    @GetMapping
    public ResponseEntity<List<StudentDTO>> getStudents(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long batchId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.getStudents(branchId, batchId, search, status, teacher));
    }

    @GetMapping("/page")
    public ResponseEntity<PagedResponse<StudentDTO>> getStudentsPage(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.searchPaged(branchId, search, status, page, size, teacher));
    }

    @GetMapping("/withdrawn")
    public ResponseEntity<List<StudentDTO>> getWithdrawnStudents(@AuthenticationPrincipal Teacher teacher) {
        return ResponseEntity.ok(studentService.getWithdrawnStudents(teacher));
    }

    @GetMapping("/{id}")
    public ResponseEntity<StudentDTO> getStudentById(@PathVariable Long id, @AuthenticationPrincipal Teacher teacher) {
        return ResponseEntity.ok(studentService.getStudentById(id, teacher));
    }

    @GetMapping("/{id}/transfers")
    public ResponseEntity<List<StudentTransferDTO>> getTransferHistory(
            @PathVariable Long id,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.getTransferHistory(id, teacher));
    }

    @PostMapping
    public ResponseEntity<StudentDTO> createStudent(
            @Valid @RequestBody StudentDTO dto,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.createStudent(dto, teacher));
    }

    @PostMapping("/transfer-bulk")
    public ResponseEntity<BulkTransferResultDTO> bulkTransfer(
            @Valid @RequestBody BulkTransferRequest request,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.bulkTransfer(request, teacher));
    }

    @PutMapping("/{id}")
    public ResponseEntity<StudentDTO> updateStudent(
            @PathVariable Long id,
            @Valid @RequestBody StudentDTO dto,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.updateStudent(id, dto, teacher));
    }

    @PatchMapping("/{id}/withdraw")
    public ResponseEntity<StudentDTO> withdrawStudent(
            @PathVariable Long id,
            @RequestBody(required = false) WithdrawStudentRequest request,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.withdrawStudent(id, request, teacher));
    }

    @PatchMapping("/{id}/restore")
    public ResponseEntity<StudentDTO> restoreStudent(
            @PathVariable Long id,
            @RequestBody(required = false) RestoreStudentRequest request,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.restoreStudent(id,
                request == null ? null : request.getBranchId(), teacher));
    }

    @PatchMapping("/{id}/transfer")
    public ResponseEntity<StudentDTO> transferStudent(
            @PathVariable Long id,
            @Valid @RequestBody TransferStudentRequest request,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.transferStudent(id, request, teacher));
    }

    @PutMapping("/{id}/assign-batch/{batchId}")
    public ResponseEntity<StudentDTO> assignBatch(
            @PathVariable Long id,
            @PathVariable Long batchId,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(studentService.assignBatch(id, batchId, teacher));
    }
}
