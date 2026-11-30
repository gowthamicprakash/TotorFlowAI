package com.tutorflow.backend.repository;

import com.tutorflow.backend.entity.StudentBranchHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StudentBranchHistoryRepository extends JpaRepository<StudentBranchHistory, Long> {
    List<StudentBranchHistory> findByStudentIdAndTeacherIdOrderByTransferDateDescIdDesc(
            Long studentId, Long teacherId);
}
