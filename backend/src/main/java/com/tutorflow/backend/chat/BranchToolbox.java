package com.tutorflow.backend.chat;

import com.tutorflow.backend.dto.BranchDTO;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.service.BranchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Allowlisted branch operations for the assistant. The academy identity always
 * comes from the authenticated teacher, never from the model output.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BranchToolbox {

    private final BranchService branchService;

    public BranchDTO createBranch(Teacher teacher, String name, String city, String address) {
        BranchDTO dto = BranchDTO.builder()
                .name(name)
                .city(city)
                .address(address)
                .build();
        BranchDTO created = branchService.createBranch(dto, teacher);
        log.info("event=ai_tool_executed tool=create_branch teacherId={} branchId={}",
                teacher.getId(), created.getId());
        return created;
    }

    public List<BranchDTO> listBranches(Teacher teacher) {
        return branchService.getBranchesForTeacher(teacher);
    }

    public BranchDTO archiveBranch(Teacher teacher, Long branchId) {
        BranchDTO branch = branchService.archiveBranch(branchId, teacher);
        log.info("event=ai_tool_executed tool=archive_branch teacherId={} branchId={}",
                teacher.getId(), branchId);
        return branch;
    }

    public BranchDTO restoreBranch(Teacher teacher, Long branchId) {
        BranchDTO branch = branchService.restoreBranch(branchId, teacher);
        log.info("event=ai_tool_executed tool=restore_branch teacherId={} branchId={}",
                teacher.getId(), branchId);
        return branch;
    }

    public BranchDTO updateAddress(Teacher teacher, Long branchId, String address) {
        BranchDTO branch = branchService.updateAddress(branchId, address, teacher);
        log.info("event=ai_tool_executed tool=update_branch_address teacherId={} branchId={}",
                teacher.getId(), branchId);
        return branch;
    }

    public long countActiveStudents(Teacher teacher, Long branchId) {
        return branchService.countActiveStudents(branchId, teacher);
    }
}
