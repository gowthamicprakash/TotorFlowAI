package com.tutorflow.backend.controller;

import com.tutorflow.backend.dto.BranchDTO;
import com.tutorflow.backend.dto.StudentDTO;
import com.tutorflow.backend.entity.BranchStatus;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.service.BranchService;
import com.tutorflow.backend.service.StudentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/branches")
@RequiredArgsConstructor
public class BranchController {

    private final BranchService branchService;
    private final StudentService studentService;

    @GetMapping
    public ResponseEntity<List<BranchDTO>> getBranches(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @AuthenticationPrincipal Teacher teacher
    ) {
        BranchStatus statusFilter = status == null
                ? BranchStatus.ACTIVE
                : branchService.parseStatus(status);
        return ResponseEntity.ok(branchService.getBranches(teacher, statusFilter, search));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BranchDTO> getBranchById(@PathVariable Long id, @AuthenticationPrincipal Teacher teacher) {
        return ResponseEntity.ok(branchService.getBranchById(id, teacher));
    }

    @GetMapping("/{id}/students")
    public ResponseEntity<List<StudentDTO>> getBranchStudents(
            @PathVariable Long id,
            @RequestParam(defaultValue = "ACTIVE") String status,
            @AuthenticationPrincipal Teacher teacher
    ) {
        branchService.getBranchEntity(id, teacher);
        return ResponseEntity.ok(studentService.getStudents(id, null, null, status, teacher));
    }

    @PostMapping
    public ResponseEntity<BranchDTO> createBranch(
            @Valid @RequestBody BranchDTO dto,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(branchService.createBranch(dto, teacher));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BranchDTO> updateBranch(
            @PathVariable Long id,
            @Valid @RequestBody BranchDTO dto,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(branchService.updateBranch(id, dto, teacher));
    }

    @PatchMapping("/{id}/archive")
    public ResponseEntity<BranchDTO> archiveBranch(@PathVariable Long id,
                                                   @AuthenticationPrincipal Teacher teacher) {
        return ResponseEntity.ok(branchService.archiveBranch(id, teacher));
    }

    @PatchMapping("/{id}/restore")
    public ResponseEntity<BranchDTO> restoreBranch(@PathVariable Long id,
                                                   @AuthenticationPrincipal Teacher teacher) {
        return ResponseEntity.ok(branchService.restoreBranch(id, teacher));
    }
}
